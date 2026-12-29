package io.github.ysl_ovo.douyuplus.hooks;

import org.json.JSONObject;

import de.robv.android.xposed.callbacks.XC_LoadPackage;
import io.github.ysl_ovo.douyuplus.DouyuLog;
import io.github.ysl_ovo.douyuplus.DouyuPlusConfig;

/**
 * 斗鱼 H5《麻友消消消》三消小游戏助手。
 *
 * 游戏是 Cocos Creator 3.8.8 打包的 canvas 页面（chess-res-c.soomigame.com/mjrelease），
 * 页面里没有任何可点的 DOM 按钮，所以这里不走《魔法骑士》《保卫鱼娘》那套 DOM 状态机，
 * 而是直接接管官方自己的运行时对象（字段全部来自线上未混淆包 assets/main/index.393bb.js）：
 *
 *   MatchSession.select(tokenId)          官方选牌（三消、记目标、判负都在里面）
 *   MatchSession.removeBoardTokens(ids)   官方清场入口 → goals_complete
 *   MatchSession.timer  (MatchTimer)      tick(ms) 扣 remainingMsValue，return false 即锁时间
 *   MatchSession.collector.capacity       收集槽容量，默认 7，满了判 collector_full
 *   Match3DController.commitSelection()   带三消动画的官方选牌入口（tokenNodes 提供节点）
 *
 * 模块侧只负责「进页面就注入」，玩法与数值全在游戏页右侧面板（localStorage mj_cfg_v1）。
 */
public final class MahjongHook implements H5ScriptInjector.PageSpec, H5ScriptInjector.ResourceRule {
    private static final String TAG = "DouyuPlus_Mahjong";

    /** 游戏页 URL 特征串（抓包 Referer: chess-res-c.soomigame.com/mjrelease/index.html） */
    private static final String PAGE_FLAG = "soomigame.com/mjrelease";
    /** 脚本自绘面板的 DOM id */
    private static final String PANEL_ID = "mj_panel";
    /**
     * 网络层注入用的文档标记：斗鱼把这款套在 www.douyu.com/pages/dy-game-middleware 壳页里，
     * 游戏在跨域 iframe 中，evaluateJavascript 够不到；只能拦 iframe 自己的 index.html 改写。
     */
    private static final String HTML_MARKER = "mjrelease/index.html";
    /** 面板脚本 */
    private static final String SCRIPT_ASSET = "mahjong.js";
    /** 引擎数值层（自动消除 / 锁时间 / 槽扩容 / 清场 / 复活） */
    private static final String ENGINE_ASSET = "mahjong_engine.js";

    private static final MahjongHook SPEC = new MahjongHook();
    private static volatile String sCoreScript;
    private static volatile String sEngineScript;

    private MahjongHook() {
    }

    public static void hook(XC_LoadPackage.LoadPackageParam lpparam) {
        H5ScriptInjector.install(lpparam.classLoader, SPEC);
        // 跨域 iframe 场景：拦截 iframe 文档并在网络层内联脚本
        H5ScriptInjector.installResourceRule(SPEC);
    }

    public static int reloadActiveGamePages() {
        return H5ScriptInjector.reloadActivePages(PAGE_FLAG);
    }

    /** 已打开的页面立刻开始挂机 */
    public static int startOnActivePages() {
        return H5ScriptInjector.runOnActivePages(PAGE_FLAG, __cmd("start"));
    }

    /** 已打开的页面立刻停手 */
    public static int stopOnActivePages() {
        return H5ScriptInjector.runOnActivePages(PAGE_FLAG, __cmd("stop"));
    }

    /** 已打开的页面立刻清场（官方 removeBoardTokens） */
    public static int clearOnActivePages() {
        return H5ScriptInjector.runOnActivePages(PAGE_FLAG,
                "(function(){try{if(window.__MJ&&window.__MJ.clear){return String(window.__MJ.clear());}}catch(e){}return 'none';})()");
    }

    /** 探测一次运行时对象，把结果打到页面日志 */
    public static int probeOnActivePages() {
        return H5ScriptInjector.runOnActivePages(PAGE_FLAG,
                "(function(){try{if(window.__MJ_ENGINE&&window.__MJ_ENGINE.probe){window.__MJ_ENGINE.probe();return 'ok';}}catch(e){}return 'none';})()");
    }

    private static String __cmd(String cmd) {
        return "(function(){try{if(window.__MJ&&window.__MJ.cmd){window.__MJ.cmd('" + cmd + "');return 'ok';}}catch(e){}return 'none';})()";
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
    public String htmlMarker() {
        return HTML_MARKER;
    }

    @Override
    public String buildInlineScript() {
        return buildPayload();
    }

    @Override
    public String buildPayload() {
        String core = ensureCoreScript();
        if (core == null) {
            return null;
        }
        String engine = ensureEngineScript();
        if (engine == null) {
            engine = "";
        }
        String prelude = "(function(){try{window.__MJ_CFG=" + buildCfgJson() + ";}catch(e){}})();\n";
        String tail = "\n;(function(){try{if(window.__MJ&&window.__MJ.cfg&&window.__MJ_CFG){"
                + "for(var k in window.__MJ_CFG){window.__MJ.cfg[k]=window.__MJ_CFG[k];}"
                + "if(window.__MJ_ENGINE){for(var k2 in window.__MJ_CFG){window.__MJ_ENGINE.cfg[k2]=window.__MJ_CFG[k2];}}}}catch(e){}})();\n";
        return prelude + engine + "\n" + core + tail;
    }

    private static String ensureCoreScript() {
        String core = sCoreScript;
        if (core != null) {
            return core;
        }
        synchronized (MahjongHook.class) {
            if (sCoreScript != null) {
                return sCoreScript;
            }
            String raw = H5ScriptInjector.loadScript(SCRIPT_ASSET);
            if (raw == null || raw.isEmpty()) {
                DouyuLog.d(TAG, SCRIPT_ASSET + " not found in module assets");
                return null;
            }
            sCoreScript = raw;
            DouyuLog.d(TAG, "script asset loaded: " + raw.length() + " chars");
            return sCoreScript;
        }
    }

    private static String ensureEngineScript() {
        String cached = sEngineScript;
        if (cached != null) {
            return cached;
        }
        synchronized (MahjongHook.class) {
            if (sEngineScript != null) {
                return sEngineScript;
            }
            String raw = H5ScriptInjector.loadScript(ENGINE_ASSET);
            if (raw == null || raw.isEmpty()) {
                DouyuLog.d(TAG, ENGINE_ASSET + " not found in module assets");
                return null;
            }
            sEngineScript = raw;
            DouyuLog.d(TAG, "engine asset loaded: " + raw.length() + " chars");
            return sEngineScript;
        }
    }

    /** 模块只下发注入许可；玩法项全部在页面面板（localStorage mj_cfg_v1）里改，面板值优先。 */
    private static String buildCfgJson() {
        JSONObject obj = new JSONObject();
        try {
            obj.put("engineOn", true);
        } catch (Throwable t) {
            DouyuLog.d(TAG, "build cfg json failed: " + t);
        }
        return obj.toString();
    }
}
