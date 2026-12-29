package io.github.ysl_ovo.douyuplus.hooks;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;
import android.webkit.ValueCallback;
import android.webkit.WebSettings;
import android.webkit.WebView;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.zip.GZIPInputStream;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import io.github.ysl_ovo.douyuplus.DouyuLog;

/**
 * 斗鱼 H5 活动页脚本注入器（通用层）。
 *
 * 一个页面 = 一个 {@link PageSpec}：页面 URL 特征、面板 DOM id、脚本组装方式。
 * 本类负责与 WebView 打交道的那部分：
 *   1. 同时 hook 系统 WebView 与腾讯 X5 WebView 的构造 / loadUrl；
 *   2. URL 命中某个 PageSpec.pageFlag() 就注入该 spec 组装的载荷；
 *   3. 注入后按 1.5s / 4s / 8s 复检面板是否出现，缺失补注；
 *   4. 提供脚本资源读取（宿主 assets / 模块 apk / 类加载器三路兜底）。
 */
public final class H5ScriptInjector {
    private static final String TAG = "DouyuPlus_H5Injector";
    private static final int[] RETRY_DELAYS = new int[]{1500, 4000, 8000};

    /** 页面脚本说明 */
    public interface PageSpec {
        /** 用于识别页面的 URL 子串 */
        String pageFlag();

        /** 脚本自绘面板的 DOM id，用来判断注入是否成功 */
        String panelId();

        /** 组装本次要执行的完整 JS（含配置前置脚本） */
        String buildPayload();
    }

    /**
     * 网络层注入规则：用于「游戏在跨域 iframe 里、evaluateJavascript 够不到」的页面。
     * 命中 {@link #htmlMarker()} 的文档请求会被拦截，脚本内联进 HTML 末尾，
     * 于是脚本在 iframe 自己的上下文里执行。
     */
    public interface ResourceRule {
        /** 页面 URL 特征（与 PageSpec 一致，仅用于日志/诊断） */
        String pageFlag();

        /** 需要改写的文档 URL 片段，例如 "mjrelease/index.html" */
        String htmlMarker();

        /** 要内联进 HTML 的完整 JS */
        String buildInlineScript();
    }

    private static final List<ResourceRule> sRules = new ArrayList<>();
    /** 已被 hook 的 shouldInterceptRequest 方法签名，避免重复挂 */
    private static final Set<String> sInterceptHooked = new LinkedHashSet<>();
    /** 原始 HTML 缓存：URL -> [抓取时间, 内容] */
    private static final Map<String, Object[]> sHtmlCache = new LinkedHashMap<String, Object[]>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Object[]> eldest) {
            return size() > 8;
        }
    };

    private static final Handler sMain = new Handler(Looper.getMainLooper());
    private static final Map<Object, Long> sViews = new WeakHashMap<>();
    private static final Map<String, PageSpec> sSpecs = new LinkedHashMap<>();
    private static boolean sHooked = false;
    private static final Map<String, String> sAssetCache = new LinkedHashMap<>();

    private H5ScriptInjector() {
    }

    public static synchronized void install(ClassLoader cl, PageSpec spec) {
        sSpecs.put(spec.pageFlag(), spec);
        if (sHooked || cl == null) {
            return;
        }
        sHooked = true;
        hookWebViewClass(cl, "android.webkit.WebView");
        hookWebViewClass(cl, "com.tencent.smtt.sdk.WebView");
        DouyuLog.d(TAG, "injector installed, pages=" + sSpecs.keySet());
    }

    public static synchronized void installResourceRule(ResourceRule rule) {
        if (rule == null) {
            return;
        }
        for (ResourceRule r : sRules) {
            if (r.htmlMarker().equals(rule.htmlMarker())) {
                return;
            }
        }
        sRules.add(rule);
        DouyuLog.d(TAG, "resource rule installed: " + rule.htmlMarker());
    }

    private static void hookWebViewClass(final ClassLoader cl, final String className) {
        Class<?> webViewCls;
        try {
            webViewCls = XposedHelpers.findClass(className, cl);
        } catch (Throwable t) {
            DouyuLog.d(TAG, className + " not found, skip");
            return;
        }

        try {
            XposedBridge.hookAllConstructors(webViewCls, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.thisObject != null) {
                        track(param.thisObject);
                    }
                }
            });
        } catch (Throwable t) {
            DouyuLog.d(TAG, className + " constructor hook failed: " + t.getMessage());
        }

        try {
            XposedHelpers.findAndHookMethod(webViewCls, "loadUrl", String.class, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    Object url = param.args[0];
                    if (param.thisObject != null && url instanceof String) {
                        onLoadUrl(param.thisObject, (String) url);
                    }
                }
            });
        } catch (Throwable t) {
            DouyuLog.d(TAG, className + ".loadUrl(String) hook failed: " + t.getMessage());
        }

        try {
            XposedHelpers.findAndHookMethod(webViewCls, "loadUrl", String.class, Map.class, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    Object url = param.args[0];
                    if (param.thisObject != null && url instanceof String) {
                        onLoadUrl(param.thisObject, (String) url);
                    }
                }
            });
        } catch (Throwable ignored) {
            // 不是所有 WebView 实现都有这个重载
        }

        // X5(TBS) 专有重载 loadUrl(String, Map, boolean)：
        // 斗鱼打开第三方域小游戏（chess-res-c.soomigame.com 这类）时常常走这个带 isAsync 的版本，
        // 只 hook 两参重载会完全看不到这次导航 —— 这是"斗鱼自家活动页能注入、第三方小游戏没面板"的常见原因。
        try {
            XposedHelpers.findAndHookMethod(webViewCls, "loadUrl", String.class, Map.class, boolean.class, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    Object url = param.args[0];
                    if (param.thisObject != null && url instanceof String) {
                        onLoadUrl(param.thisObject, (String) url);
                    }
                }
            });
        } catch (Throwable ignored) {
        }

        // loadDataWithBaseURL：容器用「壳页 + data」时，真实地址在 baseUrl 里
        try {
            XposedHelpers.findAndHookMethod(webViewCls, "loadDataWithBaseURL",
                    String.class, String.class, String.class, String.class, String.class, new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            Object base = param.args[0];
                            if (param.thisObject != null && base instanceof String) {
                                onLoadUrl(param.thisObject, (String) base);
                            }
                        }
                    });
        } catch (Throwable ignored) {
        }

        // postUrl：少数 H5 容器用 POST 打开
        try {
            XposedHelpers.findAndHookMethod(webViewCls, "postUrl", String.class, byte[].class, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    Object url = param.args[0];
                    if (param.thisObject != null && url instanceof String) {
                        onLoadUrl(param.thisObject, (String) url);
                    }
                }
            });
        } catch (Throwable ignored) {
        }

        // 兜底：页面加载完成时再判一次（重定向 / JS 跳转 / 首帧慢的情况）
        try {
            Class<?> clientCls = XposedHelpers.findClass(
                    className.startsWith("com.tencent") ? "com.tencent.smtt.sdk.WebViewClient" : "android.webkit.WebViewClient", cl);
            XposedHelpers.findAndHookMethod(webViewCls, "setWebViewClient", clientCls, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    attachFinishHook(param.thisObject, param.args[0], webViewCls);
                }
            });
        } catch (Throwable t) {
            DouyuLog.d(TAG, className + ".setWebViewClient hook failed: " + t.getMessage());
        }
    }

    /** 已挂过 onPageFinished 的 client 实例，避免同一个 client 被重复包装 */
    private static final Set<Object> sClients = Collections.newSetFromMap(new WeakHashMap<Object, Boolean>());

    private static void attachFinishHook(final Object view, Object client, final Class<?> webViewCls) {
        if (view == null || client == null) {
            return;
        }
        hookResourceIntercept(client);
        synchronized (sClients) {
            if (!sClients.add(client)) {
                return;
            }
        }
        try {
            XposedHelpers.findAndHookMethod(client.getClass(), "onPageFinished", webViewCls, String.class, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    Object v = param.args.length > 0 && param.args[0] != null ? param.args[0] : view;
                    Object u = param.args.length > 1 ? param.args[1] : null;
                    onPageFinished(v, u instanceof String ? (String) u : null);
                }
            });
        } catch (Throwable t) {
            DouyuLog.d(TAG, "onPageFinished hook failed on " + client.getClass().getName() + ": " + t.getMessage());
        }
    }

    private static void onPageFinished(final Object view, String url) {
        if (view == null) {
            return;
        }
        record(url);
        if (url == null || url.isEmpty()) {
            try {
                Object u = XposedHelpers.callMethod(view, "getUrl");
                if (u instanceof String) {
                    url = (String) u;
                }
            } catch (Throwable ignored) {
            }
        }
        if (url == null || url.isEmpty()) {
            return;
        }
        for (final PageSpec spec : sSpecs.values()) {
            if (!url.contains(spec.pageFlag())) {
                continue;
            }
            track(view);
            try {
                evaluate(view, probeJs(spec), new Consumer<String>() {
                    @Override
                    public void accept(String value) {
                        if (value != null && value.contains("1")) {
                            return;
                        }
                        try {
                            String payload = spec.buildPayload();
                            if (payload != null && !payload.isEmpty()) {
                                evaluate(view, payload, null);
                                DouyuLog.d(TAG, "onPageFinished inject: " + spec.pageFlag());
                            }
                        } catch (Throwable t) {
                            DouyuLog.d(TAG, "onPageFinished inject failed: " + t.getMessage());
                        }
                    }
                });
            } catch (Throwable t) {
                DouyuLog.d(TAG, "onPageFinished probe failed: " + t.getMessage());
            }
            return;
        }
    }

    /**
     * hook 客户端上的 shouldInterceptRequest（系统 WebView 与 X5 两种签名都挂一遍）。
     * 命中 ResourceRule.htmlMarker() 的文档请求 → 抓原文、内联脚本、以响应形式返回。
     */
    private static void hookResourceIntercept(final Object client) {
        if (sRules.isEmpty()) {
            return;
        }
        Method[] methods;
        try {
            methods = client.getClass().getMethods();
        } catch (Throwable t) {
            return;
        }
        for (final Method m : methods) {
            if (!"shouldInterceptRequest".equals(m.getName()) || m.getParameterTypes().length != 2) {
                continue;
            }
            String key = client.getClass().getName() + "#" + m.getParameterTypes()[1].getName();
            synchronized (sInterceptHooked) {
                if (!sInterceptHooked.add(key)) {
                    continue;
                }
            }
            try {
                XposedBridge.hookMethod(m, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        try {
                            Object resp = handleIntercept(param);
                            if (resp != null) {
                                param.setResult(resp);
                            }
                        } catch (Throwable t) {
                            DouyuLog.d(TAG, "intercept failed: " + t);
                        }
                    }
                });
                DouyuLog.d(TAG, "shouldInterceptRequest hooked: " + key);
            } catch (Throwable t) {
                DouyuLog.d(TAG, "hook shouldInterceptRequest failed (" + key + "): " + t.getMessage());
            }
        }
    }

    private static Object handleIntercept(XC_MethodHook.MethodHookParam param) {
        String url = extractRequestUrl(param);
        if (url == null) {
            return null;
        }
        for (ResourceRule rule : sRules) {
            if (!url.contains(rule.htmlMarker())) {
                continue;
            }
            record(url);
            String html = fetchText(url);
            if (html == null) {
                DouyuLog.d(TAG, "html fetch failed, fallback to original: " + url);
                return null;
            }
            String rewritten = H5HtmlRewriter.inject(html, rule.buildInlineScript());
            logRewrite(url, html.length(), rewritten.length());
            return buildResponse(param.args.length > 0 ? param.args[0] : null,
                    "text/html", "utf-8", rewritten.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
        return null;
    }

    private static void logRewrite(String url, int before, int after) {
        DouyuLog.d(TAG, "html rewritten (iframe inject): " + before + " -> " + after + " bytes, " + url);
    }

    private static String extractRequestUrl(XC_MethodHook.MethodHookParam param) {
        if (param.args == null) {
            return null;
        }
        for (Object a : param.args) {
            if (a instanceof String) {
                String s = (String) a;
                if (s.startsWith("http")) {
                    return s;
                }
            }
        }
        for (Object a : param.args) {
            if (a == null || a instanceof String) {
                continue;
            }
            try {
                Object u = XposedHelpers.callMethod(a, "getUrl");
                if (u != null) {
                    return String.valueOf(u);
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    /** 自己抓一次原文（静态资源，不依赖 cookie；查询串里的 code 原样带上） */
    private static String fetchText(String url) {
        synchronized (sHtmlCache) {
            Object[] hit = sHtmlCache.get(url);
            if (hit != null && System.currentTimeMillis() - (Long) hit[0] < 120_000L) {
                return (String) hit[1];
            }
        }
        HttpURLConnection conn = null;
        InputStream in = null;
        try {
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(8000);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("User-Agent",
                    "Mozilla/5.0 (Linux; Android 16; 23127PN0CC) AppleWebKit/537.36 (KHTML, like Gecko) "
                            + "Version/4.0 Chrome/154.0.8037.106 Mobile Safari/537.36, Douyu_Android");
            conn.setRequestProperty("Accept", "*/*");
            conn.setRequestProperty("x-requested-with", "air.tv.douyu.android");
            // 避免拿到 gzip 后再解一层
            conn.setRequestProperty("Accept-Encoding", "identity");
            if (conn.getResponseCode() != 200) {
                return null;
            }
            in = conn.getInputStream();
            byte[] raw = readBytes(in);
            if (raw == null) {
                return null;
            }
            if (H5HtmlRewriter.isGzip(raw)) {
                in = new GZIPInputStream(new ByteArrayInputStream(raw));
                raw = readBytes(in);
                if (raw == null) {
                    return null;
                }
            }
            String text = new String(raw, java.nio.charset.StandardCharsets.UTF_8);
            synchronized (sHtmlCache) {
                sHtmlCache.put(url, new Object[]{System.currentTimeMillis(), text});
            }
            return text;
        } catch (Throwable t) {
            DouyuLog.d(TAG, "fetch html failed: " + t);
            return null;
        } finally {
            try {
                if (in != null) {
                    in.close();
                }
            } catch (Throwable ignored) {
            }
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private static byte[] readBytes(InputStream in) {
        if (in == null) {
            return null;
        }
        ByteArrayOutputStream bos = new ByteArrayOutputStream(16 * 1024);
        byte[] buf = new byte[4096];
        int n;
        try {
            while ((n = in.read(buf)) > 0) {
                bos.write(buf, 0, n);
            }
        } catch (IOException e) {
            return null;
        }
        return bos.toByteArray();
    }

    /** 按宿主类型构造 WebResourceResponse（系统 WebView 与 X5 的类不同，构造器也不同） */
    private static Object buildResponse(Object view, String mime, String charset, byte[] body) {
        ClassLoader cl = view != null ? view.getClass().getClassLoader() : H5ScriptInjector.class.getClassLoader();
        String respName = (view != null && view.getClass().getName().contains("smtt"))
                ? "com.tencent.smtt.export.external.interfaces.WebResourceResponse"
                : "android.webkit.WebResourceResponse";
        try {
            Class<?> respCls = Class.forName(respName, false, cl);
            java.io.InputStream stream = new ByteArrayInputStream(body);
            Object resp = instantiate(respCls, mime, charset, stream);
            if (resp == null) {
                return null;
            }
            Map<String, String> headers = new LinkedHashMap<>();
            headers.put("Content-Type", mime + "; charset=" + charset);
            headers.put("Cache-Control", "no-store");
            try {
                XposedHelpers.callMethod(resp, "setResponseHeaders", headers);
            } catch (Throwable ignored) {
            }
            return resp;
        } catch (Throwable t) {
            DouyuLog.d(TAG, "build WebResourceResponse failed: " + t);
            return null;
        }
    }

    private static Object instantiate(Class<?> cls, String mime, String charset, java.io.InputStream stream) {
        for (java.lang.reflect.Constructor<?> c : cls.getConstructors()) {
            Class<?>[] ps = c.getParameterTypes();
            try {
                if (ps.length == 3 && ps[0] == String.class && ps[1] == String.class
                        && java.io.InputStream.class.isAssignableFrom(ps[2])) {
                    return c.newInstance(mime, charset, stream);
                }
            } catch (Throwable ignored) {
            }
        }
        for (java.lang.reflect.Constructor<?> c : cls.getConstructors()) {
            Class<?>[] ps = c.getParameterTypes();
            try {
                if (ps.length == 4 && ps[0] == String.class && ps[1] == String.class
                        && java.io.InputStream.class.isAssignableFrom(ps[2]) && Map.class.isAssignableFrom(ps[3])) {
                    Map<String, String> h = new LinkedHashMap<>();
                    h.put("Content-Type", mime + "; charset=" + charset);
                    return c.newInstance(mime, charset, stream, h);
                }
            } catch (Throwable ignored) {
            }
        }
        // X5 旧签名: (String mimeType, String encoding, int statusCode, String reasonPhrase, Map headers, InputStream data)
        for (java.lang.reflect.Constructor<?> c : cls.getConstructors()) {
            Class<?>[] ps = c.getParameterTypes();
            try {
                if (ps.length == 6 && ps[0] == String.class && ps[1] == String.class && ps[2] == int.class
                        && ps[3] == String.class && Map.class.isAssignableFrom(ps[4])
                        && java.io.InputStream.class.isAssignableFrom(ps[5])) {
                    Map<String, String> h = new LinkedHashMap<>();
                    h.put("Content-Type", mime + "; charset=" + charset);
                    return c.newInstance(mime, charset, 200, "OK", h, stream);
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static String probeJs(PageSpec spec) {
        return "(function(){try{return document.getElementById('" + spec.panelId() + "')?'1':'0';}catch(e){return '0';}})()";
    }

    private static final java.util.Deque<String> sRecentUrls = new java.util.ArrayDeque<String>();

    private static void record(String url) {
        if (url == null || url.isEmpty()) {
            return;
        }
        synchronized (sRecentUrls) {
            sRecentUrls.addFirst(new java.text.SimpleDateFormat("HH:mm:ss").format(new java.util.Date()) + "  " + url);
            while (sRecentUrls.size() > 30) {
                sRecentUrls.removeLast();
            }
        }
    }

    /** 诊断用：已注册页面特征 + 最近 30 次 WebView 导航（含未命中的） */
    public static String recentUrlsText() {
        StringBuilder sb = new StringBuilder();
        sb.append("已注册页面特征：\n");
        synchronized (sSpecs) {
            for (PageSpec spec : sSpecs.values()) {
                sb.append("  · ").append(spec.pageFlag()).append("\n");
            }
        }
        sb.append("\n最近 WebView 导航（最多 30 条）：\n");
        synchronized (sRecentUrls) {
            if (sRecentUrls.isEmpty()) {
                sb.append("  (还没捕获到任何 loadUrl / onPageFinished)\n")
                        .append("  → 说明斗鱼没有走被 hook 的加载方法，或模块没在当前进程生效");
            } else {
                for (String s : sRecentUrls) {
                    sb.append("  ").append(s).append("\n");
                }
            }
        }
        return sb.toString();
    }

    private static void track(Object view) {
        synchronized (sViews) {
            sViews.put(view, System.currentTimeMillis());
        }
    }

    private static void onLoadUrl(Object view, String url) {
        if (url == null || url.isEmpty()) {
            return;
        }
        track(view);
        record(url);
        for (PageSpec spec : sSpecs.values()) {
            if (url.contains(spec.pageFlag())) {
                DouyuLog.d(TAG, "page detected: " + spec.pageFlag() + " -> " + url);
                inject(view, spec);
                return;
            }
        }
    }

    private static void inject(final Object view, final PageSpec spec) {
        if (view == null) {
            return;
        }
        final String payload = spec.buildPayload();
        if (payload == null || payload.isEmpty()) {
            DouyuLog.d(TAG, "inject skipped: payload unavailable for " + spec.pageFlag());
            return;
        }
        sMain.post(new Runnable() {
            @Override
            public void run() {
                try {
                    enableJs(view);
                    evaluate(view, payload, null);
                    for (final int delay : RETRY_DELAYS) {
                        sMain.postDelayed(new Runnable() {
                            @Override
                            public void run() {
                                verifyAndReinject(view, spec, payload);
                            }
                        }, delay);
                    }
                } catch (Throwable t) {
                    DouyuLog.d(TAG, "inject failed: " + t);
                }
            }
        });
    }

    private static void verifyAndReinject(final Object view, final PageSpec spec, final String payload) {
        if (view == null) {
            return;
        }
        try {
            String probe = probeJs(spec);
            evaluate(view, probe, new Consumer<String>() {
                @Override
                public void accept(String value) {
                    if (value != null && value.contains("1")) {
                        return;
                    }
                    try {
                        evaluate(view, payload, null);
                        DouyuLog.d(TAG, "panel missing (" + value + "), re-injected " + spec.pageFlag());
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    /** 打开 JS / DOM 存储等必要开关，系统 WebView 直接调用，X5 走反射 */
    private static void enableJs(Object view) {
        if (view instanceof WebView) {
            WebSettings settings = ((WebView) view).getSettings();
            settings.setJavaScriptEnabled(true);
            settings.setDomStorageEnabled(true);
            settings.setDatabaseEnabled(true);
            try {
                settings.setMediaPlaybackRequiresUserGesture(false);
            } catch (Throwable ignored) {
            }
            return;
        }
        Object settings = XposedHelpers.callMethod(view, "getSettings");
        callIfExists(settings, "setJavaScriptEnabled", true);
        callIfExists(settings, "setDomStorageEnabled", true);
        callIfExists(settings, "setDatabaseEnabled", true);
        callIfExists(settings, "setMediaPlaybackRequiresUserGesture", false);
    }

    private static void callIfExists(Object target, String method, Object... args) {
        if (target == null) {
            return;
        }
        try {
            XposedHelpers.callMethod(target, method, args);
        } catch (Throwable ignored) {
        }
    }

    private static void evaluate(Object view, String js, Consumer<String> callback) {
        if (view instanceof WebView) {
            ValueCallback<String> cb = null;
            if (callback != null) {
                cb = new ValueCallback<String>() {
                    @Override
                    public void onReceiveValue(String value) {
                        callback.accept(value);
                    }
                };
            }
            ((WebView) view).evaluateJavascript(js, cb);
            return;
        }
        Object cb = callback == null ? null : buildProxyCallback(view, callback);
        XposedHelpers.callMethod(view, "evaluateJavascript", js, cb);
    }

    private static Object buildProxyCallback(Object view, final Consumer<String> consumer) {
        try {
            Method target = null;
            for (Method m : view.getClass().getMethods()) {
                if ("evaluateJavascript".equals(m.getName()) && m.getParameterTypes().length == 2) {
                    target = m;
                    break;
                }
            }
            if (target == null) {
                return null;
            }
            final Class<?> cbType = target.getParameterTypes()[1];
            if (!cbType.isInterface()) {
                return null;
            }
            return Proxy.newProxyInstance(cbType.getClassLoader(), new Class<?>[]{cbType}, new InvocationHandler() {
                @Override
                public Object invoke(Object proxy, Method method, Object[] args) {
                    if ("onReceiveValue".equals(method.getName())) {
                        String value = (args != null && args.length > 0 && args[0] != null) ? String.valueOf(args[0]) : null;
                        consumer.accept(value);
                    }
                    return null;
                }
            });
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * 对已打开的目标页面直接执行一段 JS（不用 reload 页面）。
     * 用于「立即开跑 / 停止」这类运行时命令。
     *
     * @return 命中的页面数量
     */
    public static int runOnActivePages(String pageFlag, final String js) {
        if (js == null || js.isEmpty()) {
            return 0;
        }
        final List<Object> targets = new ArrayList<>();
        synchronized (sViews) {
            for (Object view : sViews.keySet()) {
                if (view != null) {
                    targets.add(view);
                }
            }
        }
        int hit = 0;
        for (final Object view : targets) {
            String url = currentUrl(view);
            if (url != null && url.contains(pageFlag)) {
                hit++;
                sMain.post(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            evaluate(view, js, null);
                        } catch (Throwable ignored) {
                        }
                    }
                });
            }
        }
        return hit;
    }

    /**
     * 对已打开的目标页面触发 reload，让新配置随下一次注入生效。
     *
     * @return 命中的页面数量
     */
    public static int reloadActivePages(String pageFlag) {
        final List<Object> targets = new ArrayList<>();
        synchronized (sViews) {
            for (Object view : sViews.keySet()) {
                if (view != null) {
                    targets.add(view);
                }
            }
        }
        int hit = 0;
        for (final Object view : targets) {
            String url = currentUrl(view);
            if (url != null && url.contains(pageFlag)) {
                hit++;
                sMain.post(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            if (view instanceof WebView) {
                                ((WebView) view).reload();
                            } else {
                                XposedHelpers.callMethod(view, "reload");
                            }
                        } catch (Throwable ignored) {
                        }
                    }
                });
            }
        }
        return hit;
    }

    private static String currentUrl(Object view) {
        try {
            if (view instanceof WebView) {
                return ((WebView) view).getUrl();
            }
            Object url = XposedHelpers.callMethod(view, "getUrl");
            return url instanceof String ? (String) url : null;
        } catch (Throwable t) {
            return null;
        }
    }

    public static Context currentApplication() {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Object app = at.getMethod("currentApplication").invoke(null);
            if (app instanceof Context) {
                return (Context) app;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** 读取脚本资源（带内存缓存） */
    public static String loadScript(String name) {
        synchronized (sAssetCache) {
            String cached = sAssetCache.get(name);
            if (cached != null) {
                return cached;
            }
            Context ctx = currentApplication();
            String content = readAsset(ctx, name);
            if (content != null && !content.isEmpty()) {
                sAssetCache.put(name, content);
            }
            return content;
        }
    }

    /**
     * 读脚本资源，按三种部署形态依次兜底：
     * 1) 宿主 assets：NPatch 免 Root 内嵌后，模块 assets 会被合并进宿主；
     * 2) 宿主 assets 两层浅扫描，兜住被塞进子目录的情况；
     * 3) 模块 apk 内 assets/ 与类加载器资源流：LSPosed 独立安装模块时模块 apk 不在宿主里。
     */
    private static String readAsset(Context ctx, String name) {
        if (ctx != null) {
            try (InputStream in = ctx.getAssets().open(name)) {
                return readAll(in);
            } catch (Throwable ignored) {
            }
            String nested = findNestedAsset(ctx, name);
            if (nested != null) {
                try (InputStream in = ctx.getAssets().open(nested)) {
                    return readAll(in);
                } catch (Throwable ignored) {
                }
            }
        }
        for (String apk : moduleApkCandidates(ctx)) {
            try (ZipFile zip = new ZipFile(apk)) {
                ZipEntry entry = zip.getEntry("assets/" + name);
                if (entry == null) {
                    entry = zip.getEntry(name);
                }
                if (entry != null) {
                    try (InputStream in = zip.getInputStream(entry)) {
                        return readAll(in);
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        ClassLoader cl = H5ScriptInjector.class.getClassLoader();
        if (cl != null) {
            for (String candidate : new String[]{"assets/" + name, name}) {
                try (InputStream in = cl.getResourceAsStream(candidate)) {
                    if (in != null) {
                        return readAll(in);
                    }
                } catch (Throwable ignored) {
                }
            }
        }
        return null;
    }

    private static String readAll(InputStream in) {
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream(96 * 1024);
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) != -1) {
                bos.write(buf, 0, n);
            }
            return bos.toString("UTF-8");
        } catch (Throwable t) {
            return null;
        }
    }

    private static String findNestedAsset(Context ctx, String name) {
        try {
            String[] roots = ctx.getAssets().list("");
            if (roots == null) {
                return null;
            }
            for (String root : roots) {
                if (name.equals(root)) {
                    return root;
                }
                String[] children = ctx.getAssets().list(root);
                if (children == null) {
                    continue;
                }
                for (String child : children) {
                    if (name.equals(child)) {
                        return root + "/" + child;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static Set<String> moduleApkCandidates(Context ctx) {
        Set<String> paths = new LinkedHashSet<>();
        try {
            ClassLoader cl = H5ScriptInjector.class.getClassLoader();
            if (cl != null) {
                Field pathListField = findField(cl.getClass(), "pathList");
                if (pathListField != null) {
                    pathListField.setAccessible(true);
                    Object pathList = pathListField.get(cl);
                    if (pathList != null) {
                        Field dexField = findField(pathList.getClass(), "dexElements");
                        if (dexField != null) {
                            dexField.setAccessible(true);
                            Object[] elements = (Object[]) dexField.get(pathList);
                            if (elements != null) {
                                for (Object element : elements) {
                                    Field pathField = findField(element.getClass(), "path");
                                    if (pathField != null) {
                                        pathField.setAccessible(true);
                                        Object path = pathField.get(element);
                                        if (path instanceof String) {
                                            paths.add((String) path);
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        if (ctx != null) {
            try {
                ApplicationInfo info = ctx.getPackageManager()
                        .getApplicationInfo("io.github.ysl_ovo.douyuplus", PackageManager.GET_META_DATA);
                if (info != null && info.sourceDir != null) {
                    paths.add(info.sourceDir);
                }
            } catch (Throwable ignored) {
            }
        }
        return paths;
    }

    private static Field findField(Class<?> cls, String name) {
        Class<?> cur = cls;
        while (cur != null) {
            try {
                return cur.getDeclaredField(name);
            } catch (Throwable ignored) {
                cur = cur.getSuperclass();
            }
        }
        return null;
    }
}
