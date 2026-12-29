package io.github.ysl_ovo.douyuplus.hooks;

import org.json.JSONObject;

import de.robv.android.xposed.callbacks.XC_LoadPackage;
import io.github.ysl_ovo.douyuplus.DouyuLog;
import io.github.ysl_ovo.douyuplus.DouyuPlusConfig;

/**
 * 斗鱼 H5《保卫鱼娘》挂机助手（移植自 qlingzzmm01/douyu-guard-fish 的编排逻辑）。
 *
 * 和《魔法骑士》《大西瓜》的区别：
 *   原版是 Windows 端 Python + Playwright 桌面机器人（patchright 反检测、CDP 鼠标轨迹、
 *   网络响应解析），编排在 Python 里；这里把编排搬进页面内，改成纯 DOM 点击的 JS 状态机，
 *   只保留「开挑战 → 选技能 → 开始战斗 → 领宝箱 → 结算续场」这条主流程。
 *
 * 数值层（1.0.9 起按线上真实包校正，见 assets/guardfish_engine.js 头部注释）：
 *   BattleLoop 由 React fiber 里的 manager.loop 拿到，接管 4 个真实方法
 *     _dealDamage                  伤害倍率 / 秒杀
 *     _resolveAttackSpeedMul       我方攻速（冷却下限 0.2s）
 *     _updateEnemyMovement         怪物移速（对 pathProgress 增量缩比）
 *     _checkEnemiesReachedCore     锁血（检测前后把 coreHp 抬满）
 *   另加「本关清屏」：临时抬 clearScreenBossHp 后调 applyClearScreen()。
 *   默认全部关闭（100% / 关），只在设置里手动开。
 * 面板里对「绝技 / 加速 / 刷新」付费弹窗只做哨兵，出现即停手，绝不点击。
 */
public final class GuardFishHook implements H5ScriptInjector.PageSpec {
    private static final String TAG = "DouyuPlus_GuardFish";

    /** 游戏页 URL 特征串（斗鱼活动 H5，2026-06 档期，路径是 /mine 而非 /home） */
    private static final String PAGE_FLAG = "vibe-lab-act202606-game";
    /** 脚本自绘面板的 DOM id */
    private static final String PANEL_ID = "gf9_panel";
    /** 脚本文件 */
    private static final String SCRIPT_ASSET = "guardfish.js";
    /** 引擎数值层脚本（锁血 / 伤害倍率 / 攻速 / 怪物移速 / 秒杀） */
    private static final String ENGINE_ASSET = "guardfish_engine.js";

    private static final GuardFishHook SPEC = new GuardFishHook();
    private static volatile String sCoreScript;
    private static volatile String sEngineScript;

    private GuardFishHook() {
    }

    public static void hook(XC_LoadPackage.LoadPackageParam lpparam) {
        H5ScriptInjector.install(lpparam.classLoader, SPEC);
    }

    public static int reloadActiveGamePages() {
        return H5ScriptInjector.reloadActivePages(PAGE_FLAG);
    }

    /** 让已打开的页面立刻开跑（不用重载页面） */
    public static int startOnActivePages() {
        return H5ScriptInjector.runOnActivePages(PAGE_FLAG, __cmd("start"));
    }

    /** 让已打开的页面立刻清屏（免费绝技） */
    public static int clearScreenOnActivePages() {
        return H5ScriptInjector.runOnActivePages(PAGE_FLAG,
                "(function(){try{if(window.__GF9_ENGINE&&window.__GF9_ENGINE.clearScreen){"
                        + "window.__GF9_ENGINE.clearScreen();return 'ok';}}catch(e){}return 'none';})()");
    }

    /** 让已打开的页面立刻停手 */
    public static int stopOnActivePages() {
        return H5ScriptInjector.runOnActivePages(PAGE_FLAG, __cmd("stop"));
    }

    private static String __cmd(String cmd) {
        return "(function(){try{if(window.__GF9&&window.__GF9.cmd){window.__GF9.cmd('" + cmd + "');"
                + "return 'ok';}}catch(e){}return 'none';})()";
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
        String engine = ensureEngineScript();
        if (engine == null) {
            // 引擎层缺失不影响流程挂机，只少数值功能
            engine = "";
        }
        String prelude = "(function(){try{window.__GF_CFG=" + buildCfgJson() + ";}catch(e){}})();\n";
        String tail = "\n;(function(){try{if(window.__GF9&&window.__GF9.cfg&&window.__GF_CFG){"
                + "for(var k in window.__GF_CFG){window.__GF9.cfg[k]=window.__GF_CFG[k];}}}catch(e){}})();\n";
        return prelude + core + "\n" + engine + tail;
    }

    private static String ensureCoreScript() {
        String core = sCoreScript;
        if (core != null) {
            return core;
        }
        synchronized (GuardFishHook.class) {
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
        synchronized (GuardFishHook.class) {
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

    /**
     * 模块只下发「注入许可」，玩法项（自动开跑 / 技能策略 / 伤害倍率 / 锁血 / 秒杀 / 攻速 / 敌速）
     * 全部在游戏页右侧面板里改，存页面 localStorage（gf9_cfg_v2），面板优先于这里的值。
     */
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
