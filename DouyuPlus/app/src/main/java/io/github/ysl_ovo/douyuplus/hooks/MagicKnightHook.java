package io.github.ysl_ovo.douyuplus.hooks;

import org.json.JSONObject;

import de.robv.android.xposed.callbacks.XC_LoadPackage;
import io.github.ysl_ovo.douyuplus.DouyuLog;
import io.github.ysl_ovo.douyuplus.DouyuPlusConfig;

/**
 * 斗鱼 H5《魔法骑士》挂机助手（移植自 spingday97/DouyuMagicKnight）。
 *
 * 原 App 是「自己的 WebView 壳 + 注入 assets 里的 mk_part1.js / mk_part2.js」。
 * 这里去掉壳，只把注入搬进斗鱼客户端：
 *   - 页面识别与 WebView 适配交给 {@link H5ScriptInjector}；
 *   - 本类只负责两件事：识别 vibe-lab-act202608-game 页面、组装「配置 + 脚本」载荷。
 *
 * 脚本读的是 localStorage 的 mk_idle_cfg_v7，字段名取自 mk_part1.js 的 defaultCfg，
 * 所以设置面板里的开关直接就是脚本的开关。
 */
public final class MagicKnightHook implements H5ScriptInjector.PageSpec {
    private static final String TAG = "DouyuPlus_MagicKnight";

    /** 游戏页 URL 特征串（斗鱼活动 H5，2026-08 档期） */
    private static final String PAGE_FLAG = "vibe-lab-act202608-game";
    /** 脚本自绘面板的 DOM id */
    private static final String PANEL_ID = "d3-panel";
    /** 脚本读取配置的 localStorage key（v7 及之后） */
    private static final String CFG_KEY = "mk_idle_cfg_v7";

    private static final MagicKnightHook SPEC = new MagicKnightHook();
    private static volatile String sCoreScript;

    private MagicKnightHook() {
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
        String prelude = "(function(){try{var o=" + buildCfgJson()
                + ";var c={};try{c=JSON.parse(localStorage.getItem('" + CFG_KEY + "')||'{}')||{};}catch(e){c={};}"
                + "for(var k in o){c[k]=o[k];}"
                + "localStorage.setItem('" + CFG_KEY + "',JSON.stringify(c));"
                + "window.__mkModuleAt=" + System.currentTimeMillis() + ";}catch(e){}})();\n";
        return prelude + core;
    }

    private static String ensureCoreScript() {
        String core = sCoreScript;
        if (core != null) {
            return core;
        }
        synchronized (MagicKnightHook.class) {
            if (sCoreScript != null) {
                return sCoreScript;
            }
            String part1 = H5ScriptInjector.loadScript("mk_part1.js");
            String part2 = H5ScriptInjector.loadScript("mk_part2.js");
            if (part1 == null || part1.isEmpty() || part2 == null || part2.isEmpty()) {
                // 兜底：老版本单文件脚本（功能较少，但结构完整）
                String single = H5ScriptInjector.loadScript("magic_knight.js");
                if (single != null && !single.isEmpty()) {
                    DouyuLog.d(TAG, "fallback to magic_knight.js (" + single.length() + " chars)");
                    sCoreScript = single;
                    return sCoreScript;
                }
                DouyuLog.d(TAG, "mk_part1.js / mk_part2.js not found in module assets");
                return null;
            }
            sCoreScript = part1 + "\n" + part2;
            DouyuLog.d(TAG, "script assets loaded: " + part1.length() + " + " + part2.length() + " chars");
            return sCoreScript;
        }
    }

    private static String buildCfgJson() {
        JSONObject obj = new JSONObject();
        try {
            int preset = DouyuPlusConfig.getMagicKnightPreset();
            double atkScale;
            double hpScale;
            int chestRadius;
            switch (preset) {
                case 0: // 原版
                    atkScale = 1.0;
                    hpScale = 1.0;
                    chestRadius = 0;
                    break;
                case 1: // 轻度
                    atkScale = 1.25;
                    hpScale = 1.25;
                    chestRadius = 1200;
                    break;
                case 3: // 强力
                    atkScale = 2.0;
                    hpScale = 2.0;
                    chestRadius = 20000;
                    break;
                case 2: // 推荐
                default:
                    atkScale = 1.4;
                    hpScale = 1.4;
                    chestRadius = 20000;
                    break;
            }
            boolean autoOpenBox = DouyuPlusConfig.isMagicKnightAutoOpenBox();
            obj.put("enabled", true);
            obj.put("roomId", DouyuPlusConfig.getMagicKnightRoomId());
            obj.put("autoMove", DouyuPlusConfig.isMagicKnightAutoMove());
            obj.put("moveAvoidRadius", DouyuPlusConfig.getMagicKnightAvoidRadius());
            obj.put("autoSkill", DouyuPlusConfig.isMagicKnightAutoSkill());
            obj.put("autoOpenBox", autoOpenBox);
            obj.put("autoBox", autoOpenBox);
            obj.put("autoSwitchHero", DouyuPlusConfig.isMagicKnightAutoSwitchHero());
            obj.put("paceEnabled", DouyuPlusConfig.isMagicKnightPaceEnabled());
            obj.put("boostEnabled", preset != 0);
            obj.put("lockHP", preset != 0);
            obj.put("atkScale", atkScale);
            obj.put("hpScale", hpScale);
            obj.put("chestRadius", chestRadius);
            obj.put("debug", false);
        } catch (Throwable t) {
            DouyuLog.d(TAG, "build cfg json failed: " + t);
        }
        return obj.toString();
    }

    /** 供设置面板复用：脚本是否存在（用于提示资源丢失） */
    static boolean hasScriptAssets() {
        String p1 = H5ScriptInjector.loadScript("mk_part1.js");
        String p2 = H5ScriptInjector.loadScript("mk_part2.js");
        return p1 != null && !p1.isEmpty() && p2 != null && !p2.isEmpty();
    }
}
