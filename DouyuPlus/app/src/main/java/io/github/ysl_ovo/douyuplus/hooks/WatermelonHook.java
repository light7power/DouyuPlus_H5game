package io.github.ysl_ovo.douyuplus.hooks;

import org.json.JSONObject;

import de.robv.android.xposed.callbacks.XC_LoadPackage;
import io.github.ysl_ovo.douyuplus.DouyuLog;
import io.github.ysl_ovo.douyuplus.DouyuPlusConfig;

/**
 * 斗鱼 H5《大西瓜》挂机助手（移植自 spingday97/DouyuWatermelon）。
 *
 * 与《魔法骑士》不同，西瓜脚本的配置全部在内存对象 CFG 里，没有 localStorage 持久化。
 * 所以这里用「改脚本默认值」的方式下发配置：
 * 注入前把 watermelon.js 里的
 *     var CFG = { ...默认值... };
 * 改写成
 *     var CFG = Object.assign({ ...默认值... }, (window.__WM9_MODULE_CFG || {}));
 * 再把模块设置写进 window.__WM9_MODULE_CFG。这样面板初始化读到的就是模块配置，
 * 面板控件与真实运行值一致，不会出现「勾选状态和实际行为不符」。
 *
 * 脚本每次注入还有 `__WM9_ACTIVE__` 去重，所以补注时不会重复开循环；
 * 载荷尾部额外把 module cfg 覆盖回 window.__WM9__.cfg，保证补注时配置也同步。
 */
public final class WatermelonHook implements H5ScriptInjector.PageSpec {
    private static final String TAG = "DouyuPlus_Watermelon";

    /** 游戏页 URL 特征串（斗鱼活动 H5，2026-07 档期） */
    private static final String PAGE_FLAG = "vibe-lab-act202607-game";
    /** 脚本自绘面板的 DOM id */
    private static final String PANEL_ID = "wm9_panel";
    /** 脚本文件 */
    private static final String SCRIPT_ASSET = "watermelon.js";
    /** 脚本内默认配置锚点（改写时按这两个字符串定位） */
    private static final String CFG_ANCHOR = "var CFG = {";
    private static final String CFG_END = "\n  };";

    private static final WatermelonHook SPEC = new WatermelonHook();
    private static volatile String sCoreScript;

    private WatermelonHook() {
    }

    public static void hook(XC_LoadPackage.LoadPackageParam lpparam) {
        H5ScriptInjector.install(lpparam.classLoader, SPEC);
    }

    public static int reloadActiveGamePages() {
        return H5ScriptInjector.reloadActivePages(PAGE_FLAG);
    }

    @Override
    public String pageFlag() {
        return PAGE_FLAG;
    }

    @Override
    public String panelId() {
        return PANEL_ID;
    }

    @Override
    public String buildPayload() {
        String core = ensureCoreScript();
        if (core == null) {
            return null;
        }
        String prelude = "(function(){try{window.__WM9_MODULE_CFG=" + buildCfgJson() + ";}catch(e){}})();\n";
        String tail = "\n;(function(){try{if(window.__WM9__&&window.__WM9__.cfg&&window.__WM9_MODULE_CFG){"
                + "for(var k in window.__WM9_MODULE_CFG){window.__WM9__.cfg[k]=window.__WM9_MODULE_CFG[k];}}}catch(e){}})();\n";
        return prelude + core + tail;
    }

    private static String ensureCoreScript() {
        String core = sCoreScript;
        if (core != null) {
            return core;
        }
        synchronized (WatermelonHook.class) {
            if (sCoreScript != null) {
                return sCoreScript;
            }
            String raw = H5ScriptInjector.loadScript(SCRIPT_ASSET);
            if (raw == null || raw.isEmpty()) {
                DouyuLog.d(TAG, SCRIPT_ASSET + " not found in module assets");
                return null;
            }
            String patched = patchCfgDefaults(raw);
            if (patched.equals(raw)) {
                DouyuLog.d(TAG, "CFG anchor not found, script runs with its own defaults");
            }
            sCoreScript = patched;
            DouyuLog.d(TAG, "script asset loaded: " + raw.length() + " chars");
            return sCoreScript;
        }
    }

    /** 把脚本里的默认配置块改写成 Object.assign(默认值, 模块覆盖) */
    private static String patchCfgDefaults(String src) {
        int start = src.indexOf(CFG_ANCHOR);
        if (start < 0) {
            return src;
        }
        int end = src.indexOf(CFG_END, start);
        if (end < 0) {
            return src;
        }
        String body = src.substring(start + CFG_ANCHOR.length(), end);
        String head = src.substring(0, start);
        String rest = src.substring(end + CFG_END.length());
        return head
                + "var CFG = Object.assign({" + body + "}, (window.__WM9_MODULE_CFG || {}));"
                + rest;
    }

    private static String buildCfgJson() {
        JSONObject obj = new JSONObject();
        try {
            obj.put("autoRun", DouyuPlusConfig.isWatermelonAutoRun());
            obj.put("feedOn", DouyuPlusConfig.isWatermelonFeedOn());
            obj.put("feedLevel", DouyuPlusConfig.getWatermelonFeedLevel());
            obj.put("mergeOn", DouyuPlusConfig.isWatermelonMergeOn());
            obj.put("sweepOn", DouyuPlusConfig.isWatermelonSweepOn());
            obj.put("realHammerOn", DouyuPlusConfig.isWatermelonRealHammerOn());
            obj.put("spendCoins", DouyuPlusConfig.isWatermelonSpendCoins());
        } catch (Throwable t) {
            DouyuLog.d(TAG, "build cfg json failed: " + t);
        }
        return obj.toString();
    }
}
