package io.github.ysl_ovo.douyuplus;

import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;

public class DouyuPlusConfig {
    private static final String PREF_NAME = "douyuplus_settings";
    private static volatile SharedPreferences sPrefs;

    public static final String KEY_AD_BLOCK = "enable_ad_block";
    public static final String KEY_PAD_MODE = "enable_pad_mode";
    public static final String KEY_HOME_FOLLOW_TAB = "enable_home_follow_tab";
    public static final String KEY_DANMU_CLEAN = "enable_danmu_clean";
    public static final String KEY_DANMU_SUFFIX = "enable_danmu_suffix";
    public static final String KEY_DANMU_MERGE = "enable_danmu_merge";
    public static final String KEY_DANMU_MERGE_SUB_SCALE = "danmu_merge_sub_scale";
    public static final String KEY_DANMU_MERGE_EXPAND_FACTOR = "danmu_merge_expand_factor";
    public static final String KEY_DANMU_MERGE_DISTANCE_RATIO = "danmu_merge_distance_ratio";
    public static final int MIN_DANMU_MERGE_SUB_SCALE = 40;
    public static final int MAX_DANMU_MERGE_SUB_SCALE = 120;
    public static final int DEFAULT_DANMU_MERGE_SUB_SCALE = 75;
    public static final int MIN_DANMU_MERGE_EXPAND_FACTOR = 0;
    public static final int MAX_DANMU_MERGE_EXPAND_FACTOR = 200;
    public static final int DEFAULT_DANMU_MERGE_EXPAND_FACTOR = 100;
    public static final int MIN_DANMU_MERGE_DISTANCE_RATIO = 10;
    public static final int MAX_DANMU_MERGE_DISTANCE_RATIO = 100;
    public static final int DEFAULT_DANMU_MERGE_DISTANCE_RATIO = 75;

    private static volatile int sCachedDanmuMergeSubScale = -1;
    private static volatile int sCachedDanmuMergeExpandFactor = -1;
    private static volatile int sCachedDanmuMergeDistanceRatio = -1;
    public static final String KEY_ADD_ONE_NO_CD = "enable_add_one_no_cd";
    public static final String KEY_PERFORMANCE = "enable_performance";
    public static final String KEY_AI_STRENGTHEN = "enable_ai_strengthen";
    public static final String KEY_DEBUG_MODE = "enable_debug_mode";
    public static final String KEY_AI_STRENGTHEN_SGSR_LEVEL = "ai_strengthen_sgsr_level";
    public static final String KEY_AI_STRENGTHEN_CAS_LEVEL = "ai_strengthen_cas_level";
    public static final int DEFAULT_SGSR_LEVEL = 60;
    public static final int DEFAULT_CAS_LEVEL = 70;

    public static final String KEY_AUTO_QUALITY_MODE = "auto_quality_mode";
    public static final int AUTO_QUALITY_OFF = 0;
    public static final int AUTO_QUALITY_WIFI_ONLY = 1;
    public static final int AUTO_QUALITY_ALWAYS = 2;
    public static final int DEFAULT_AUTO_QUALITY_MODE = AUTO_QUALITY_WIFI_ONLY;

    public static final String KEY_AUTO_SWITCH_LINE = "enable_auto_switch_line";
    public static final boolean DEFAULT_AUTO_SWITCH_LINE = false;

    // === 斗鱼 H5《魔法骑士》挂机助手（移植自 DouyuMagicKnight）===
    public static final String KEY_MK_ENABLED = "enable_magic_knight";
    public static final boolean DEFAULT_MK_ENABLED = true;
    public static final String KEY_MK_PRESET = "magic_knight_preset";
    public static final int DEFAULT_MK_PRESET = 2; // 推荐
    public static final String KEY_MK_AUTO_MOVE = "magic_knight_auto_move";
    public static final boolean DEFAULT_MK_AUTO_MOVE = true;
    public static final String KEY_MK_AVOID_RADIUS = "magic_knight_avoid_radius";
    public static final int MIN_MK_AVOID_RADIUS = 80;
    public static final int MAX_MK_AVOID_RADIUS = 400;
    public static final int DEFAULT_MK_AVOID_RADIUS = 220;
    public static final String KEY_MK_AUTO_SKILL = "magic_knight_auto_skill";
    public static final boolean DEFAULT_MK_AUTO_SKILL = true;
    public static final String KEY_MK_AUTO_OPEN_BOX = "magic_knight_auto_open_box";
    public static final boolean DEFAULT_MK_AUTO_OPEN_BOX = true;
    public static final String KEY_MK_AUTO_SWITCH_HERO = "magic_knight_auto_switch_hero";
    public static final boolean DEFAULT_MK_AUTO_SWITCH_HERO = false;
    public static final String KEY_MK_PACE = "magic_knight_pace";
    public static final boolean DEFAULT_MK_PACE = false;
    public static final String KEY_MK_ROOM_ID = "magic_knight_room_id";
    public static final String DEFAULT_MK_ROOM_ID = "11921577";

    // === 斗鱼 H5《大西瓜》挂机助手（移植自 DouyuWatermelon）===
    public static final String KEY_WM_ENABLED = "enable_watermelon";
    public static final boolean DEFAULT_WM_ENABLED = true;
    public static final String KEY_WM_AUTO_RUN = "watermelon_auto_run";
    public static final boolean DEFAULT_WM_AUTO_RUN = false;
    public static final String KEY_WM_FEED = "watermelon_feed";
    public static final boolean DEFAULT_WM_FEED = true;
    public static final String KEY_WM_FEED_LEVEL = "watermelon_feed_level";
    public static final int MIN_WM_FEED_LEVEL = 1;
    public static final int MAX_WM_FEED_LEVEL = 11;
    public static final int DEFAULT_WM_FEED_LEVEL = 9;
    public static final String KEY_WM_MERGE = "watermelon_merge";
    public static final boolean DEFAULT_WM_MERGE = true;
    public static final String KEY_WM_SWEEP = "watermelon_sweep";
    public static final boolean DEFAULT_WM_SWEEP = true;
    public static final String KEY_WM_REAL_HAMMER = "watermelon_real_hammer";
    public static final boolean DEFAULT_WM_REAL_HAMMER = true;
    public static final String KEY_WM_SPEND_COINS = "watermelon_spend_coins";
    public static final boolean DEFAULT_WM_SPEND_COINS = true;

    // === 斗鱼 H5《保卫鱼娘》挂机助手（移植自 douyu-guard-fish）===
    public static final String KEY_GF_ENABLED = "enable_guardfish";
    public static final boolean DEFAULT_GF_ENABLED = true;
    public static final String KEY_GF_AUTO_RUN = "guardfish_auto_run";
    public static final boolean DEFAULT_GF_AUTO_RUN = false;
    public static final String KEY_GF_SKILL_MODE = "guardfish_skill_mode";
    public static final int GF_SKILL_OFF = 0;
    public static final int GF_SKILL_RANDOM = 1;
    public static final int GF_SKILL_SCORE = 2;
    public static final int DEFAULT_GF_SKILL_MODE = GF_SKILL_RANDOM;
    public static final String KEY_GF_CLAIM = "guardfish_auto_claim";
    public static final boolean DEFAULT_GF_CLAIM = true;
    public static final String KEY_GF_COIN_PLAY = "guardfish_coin_play";
    public static final boolean DEFAULT_GF_COIN_PLAY = false;
    // —— 引擎数值层（改游戏内数值，风控风险最高，默认全关）
    public static final String KEY_GF_DMG_PCT = "guardfish_dmg_pct";
    public static final int MIN_GF_DMG_PCT = 100;
    public static final int MAX_GF_DMG_PCT = 2000;
    public static final int DEFAULT_GF_DMG_PCT = 100;
    public static final String KEY_GF_LOCK_HP = "guardfish_lock_hp";
    public static final boolean DEFAULT_GF_LOCK_HP = false;
    public static final String KEY_GF_ONE_HIT = "guardfish_one_hit";
    public static final boolean DEFAULT_GF_ONE_HIT = false;
    public static final String KEY_GF_ATK_PCT = "guardfish_atk_pct";
    public static final int MIN_GF_ATK_PCT = 100;
    public static final int MAX_GF_ATK_PCT = 1000;
    public static final int DEFAULT_GF_ATK_PCT = 100;
    public static final String KEY_GF_ENEMY_SPD_PCT = "guardfish_enemy_spd_pct";
    public static final int MIN_GF_ENEMY_SPD_PCT = 0;
    public static final int MAX_GF_ENEMY_SPD_PCT = 100;
    public static final int DEFAULT_GF_ENEMY_SPD_PCT = 100;

    // === 斗鱼 H5《麻友消消消》三消小游戏助手 ===
    public static final String KEY_MJ_ENABLED = "enable_mahjong";
    public static final boolean DEFAULT_MJ_ENABLED = true;

    public static final String KEY_FOLLOW_ALL_SORT = "follow_last_all_sort";
    public static final String KEY_FOLLOW_LIVE_SORT = "follow_last_live_sort";
    public static final int DEFAULT_FOLLOW_SORT = 4; // FREQUENT_VISIT

    public static final String KEY_HIDE_BOTTOM_PLUS = "hide_bottom_plus";
    public static final boolean DEFAULT_HIDE_BOTTOM_PLUS = true;

    public static final String KEY_DEFAULT_START_PAGE = "default_start_page";
    public static final int START_PAGE_HOME = 0;
    public static final int START_PAGE_FOLLOW = 1;
    public static final int START_PAGE_DYNAMIC = 2;
    public static final int START_PAGE_MINE = 3;
    public static final int DEFAULT_START_PAGE = START_PAGE_HOME;

    public static void init(Context context) {
        if (sPrefs == null && context != null) {
            Context appCtx = context.getApplicationContext();
            if (appCtx == null) {
                appCtx = context;
            }
            sPrefs = appCtx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        }
    }

    private static SharedPreferences getPrefs(Context context) {
        if (sPrefs == null && context != null) {
            init(context);
        }
        if (sPrefs == null) {
            try {
                Class<?> atCls = Class.forName("android.app.ActivityThread");
                Application app = (Application) atCls.getMethod("currentApplication").invoke(null);
                if (app != null) {
                    init(app);
                }
            } catch (Throwable ignored) {}
        }
        return sPrefs;
    }

    public static boolean isEnabled(String key, boolean defValue) {
        SharedPreferences prefs = getPrefs(null);
        return prefs != null ? prefs.getBoolean(key, defValue) : defValue;
    }

    public static boolean isEnabled(Context context, String key, boolean defValue) {
        SharedPreferences prefs = getPrefs(context);
        return prefs != null ? prefs.getBoolean(key, defValue) : defValue;
    }

    public static void setEnabled(Context context, String key, boolean value) {
        SharedPreferences prefs = getPrefs(context);
        if (prefs != null) {
            prefs.edit().putBoolean(key, value).commit();
        }
    }

    public static boolean isPadModeEnabled() {
        return isEnabled(KEY_PAD_MODE, false);
    }

    public static boolean isAdBlockEnabled() {
        return isEnabled(KEY_AD_BLOCK, true);
    }

    public static boolean isHomeFollowTabEnabled() {
        return isEnabled(KEY_HOME_FOLLOW_TAB, true);
    }

    public static boolean isDanmuCleanEnabled() {
        return isEnabled(KEY_DANMU_CLEAN, true);
    }

    public static boolean isDanmuSuffixEnabled() {
        return isEnabled(KEY_DANMU_SUFFIX, true);
    }

    public static boolean isDanmuMergeEnabled() {
        return isEnabled(KEY_DANMU_MERGE, true);
    }

    private static int clampInt(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    public static int getDanmuMergeSubScale() {
        int cached = sCachedDanmuMergeSubScale;
        if (cached >= 0) {
            return cached;
        }
        return getDanmuMergeSubScale(null);
    }

    public static int getDanmuMergeSubScale(Context context) {
        int cached = sCachedDanmuMergeSubScale;
        if (cached >= 0) {
            return cached;
        }
        SharedPreferences prefs = getPrefs(context);
        int raw = prefs != null ? prefs.getInt(KEY_DANMU_MERGE_SUB_SCALE, DEFAULT_DANMU_MERGE_SUB_SCALE) : DEFAULT_DANMU_MERGE_SUB_SCALE;
        int val = clampInt(raw, MIN_DANMU_MERGE_SUB_SCALE, MAX_DANMU_MERGE_SUB_SCALE);
        if (prefs != null) {
            sCachedDanmuMergeSubScale = val;
        }
        return val;
    }

    public static void setDanmuMergeSubScale(Context context, int percent) {
        int val = clampInt(percent, MIN_DANMU_MERGE_SUB_SCALE, MAX_DANMU_MERGE_SUB_SCALE);
        sCachedDanmuMergeSubScale = val;
        SharedPreferences prefs = getPrefs(context);
        if (prefs != null) {
            prefs.edit().putInt(KEY_DANMU_MERGE_SUB_SCALE, val).apply();
        }
    }

    public static int getDanmuMergeExpandFactor() {
        int cached = sCachedDanmuMergeExpandFactor;
        if (cached >= 0) {
            return cached;
        }
        return getDanmuMergeExpandFactor(null);
    }

    public static int getDanmuMergeExpandFactor(Context context) {
        int cached = sCachedDanmuMergeExpandFactor;
        if (cached >= 0) {
            return cached;
        }
        SharedPreferences prefs = getPrefs(context);
        int raw = prefs != null ? prefs.getInt(KEY_DANMU_MERGE_EXPAND_FACTOR, DEFAULT_DANMU_MERGE_EXPAND_FACTOR) : DEFAULT_DANMU_MERGE_EXPAND_FACTOR;
        int val = clampInt(raw, MIN_DANMU_MERGE_EXPAND_FACTOR, MAX_DANMU_MERGE_EXPAND_FACTOR);
        if (prefs != null) {
            sCachedDanmuMergeExpandFactor = val;
        }
        return val;
    }

    public static void setDanmuMergeExpandFactor(Context context, int percent) {
        int val = clampInt(percent, MIN_DANMU_MERGE_EXPAND_FACTOR, MAX_DANMU_MERGE_EXPAND_FACTOR);
        sCachedDanmuMergeExpandFactor = val;
        SharedPreferences prefs = getPrefs(context);
        if (prefs != null) {
            prefs.edit().putInt(KEY_DANMU_MERGE_EXPAND_FACTOR, val).apply();
        }
    }

    public static int getDanmuMergeDistanceRatio() {
        int cached = sCachedDanmuMergeDistanceRatio;
        if (cached >= 0) {
            return cached;
        }
        return getDanmuMergeDistanceRatio(null);
    }

    public static int getDanmuMergeDistanceRatio(Context context) {
        int cached = sCachedDanmuMergeDistanceRatio;
        if (cached >= 0) {
            return cached;
        }
        SharedPreferences prefs = getPrefs(context);
        int raw = prefs != null ? prefs.getInt(KEY_DANMU_MERGE_DISTANCE_RATIO, DEFAULT_DANMU_MERGE_DISTANCE_RATIO) : DEFAULT_DANMU_MERGE_DISTANCE_RATIO;
        int val = clampInt(raw, MIN_DANMU_MERGE_DISTANCE_RATIO, MAX_DANMU_MERGE_DISTANCE_RATIO);
        if (prefs != null) {
            sCachedDanmuMergeDistanceRatio = val;
        }
        return val;
    }

    public static void setDanmuMergeDistanceRatio(Context context, int percent) {
        int val = clampInt(percent, MIN_DANMU_MERGE_DISTANCE_RATIO, MAX_DANMU_MERGE_DISTANCE_RATIO);
        sCachedDanmuMergeDistanceRatio = val;
        SharedPreferences prefs = getPrefs(context);
        if (prefs != null) {
            prefs.edit().putInt(KEY_DANMU_MERGE_DISTANCE_RATIO, val).apply();
        }
    }

    public static boolean isAddOneNoCdEnabled() {
        return isEnabled(KEY_ADD_ONE_NO_CD, true);
    }

    public static boolean isPerformanceEnabled() {
        return isEnabled(KEY_PERFORMANCE, true);
    }

    public static boolean isAiStrengthenEnabled() {
        return isEnabled(KEY_AI_STRENGTHEN, true);
    }

    public static boolean isDebugModeEnabled() {
        return isEnabled(KEY_DEBUG_MODE, false);
    }

    public static int getSgsrLevel(Context context) {
        SharedPreferences prefs = getPrefs(context);
        return prefs != null ? prefs.getInt(KEY_AI_STRENGTHEN_SGSR_LEVEL, DEFAULT_SGSR_LEVEL) : DEFAULT_SGSR_LEVEL;
    }

    public static void setSgsrLevel(Context context, int level) {
        SharedPreferences prefs = getPrefs(context);
        if (prefs != null) {
            prefs.edit().putInt(KEY_AI_STRENGTHEN_SGSR_LEVEL, level).commit();
        }
    }

    public static int getCasLevel(Context context) {
        SharedPreferences prefs = getPrefs(context);
        return prefs != null ? prefs.getInt(KEY_AI_STRENGTHEN_CAS_LEVEL, DEFAULT_CAS_LEVEL) : DEFAULT_CAS_LEVEL;
    }

    public static void setCasLevel(Context context, int level) {
        SharedPreferences prefs = getPrefs(context);
        if (prefs != null) {
            prefs.edit().putInt(KEY_AI_STRENGTHEN_CAS_LEVEL, level).commit();
        }
    }

    public static int getPackedEnhanceLevel() {
        return getPackedEnhanceLevel(null);
    }

    public static int getPackedEnhanceLevel(Context context) {
        int sgsr = getSgsrLevel(context);
        int cas = getCasLevel(context);
        return 100000 + sgsr * 1000 + cas;
    }

    public static int getAutoQualityMode(Context context) {
        SharedPreferences prefs = getPrefs(context);
        return prefs != null ? prefs.getInt(KEY_AUTO_QUALITY_MODE, DEFAULT_AUTO_QUALITY_MODE) : DEFAULT_AUTO_QUALITY_MODE;
    }

    public static void setAutoQualityMode(Context context, int mode) {
        SharedPreferences prefs = getPrefs(context);
        if (prefs != null) {
            prefs.edit().putInt(KEY_AUTO_QUALITY_MODE, mode).commit();
        }
    }

    public static boolean isHideBottomPlus() {
        return isHideBottomPlus(null);
    }

    public static boolean isHideBottomPlus(Context context) {
        return isEnabled(context, KEY_HIDE_BOTTOM_PLUS, DEFAULT_HIDE_BOTTOM_PLUS);
    }

    public static void setHideBottomPlus(Context context, boolean hide) {
        setEnabled(context, KEY_HIDE_BOTTOM_PLUS, hide);
    }

    public static int getDefaultStartPage() {
        return getDefaultStartPage(null);
    }

    public static int getDefaultStartPage(Context context) {
        SharedPreferences prefs = getPrefs(context);
        return prefs != null ? prefs.getInt(KEY_DEFAULT_START_PAGE, DEFAULT_START_PAGE) : DEFAULT_START_PAGE;
    }

    public static void setDefaultStartPage(Context context, int page) {
        SharedPreferences prefs = getPrefs(context);
        if (prefs != null) {
            prefs.edit().putInt(KEY_DEFAULT_START_PAGE, page).commit();
        }
    }

    public static boolean isAutoSwitchLineEnabled() {
        return isAutoSwitchLineEnabled(null);
    }

    public static boolean isAutoSwitchLineEnabled(Context context) {
        return isEnabled(context, KEY_AUTO_SWITCH_LINE, DEFAULT_AUTO_SWITCH_LINE);
    }

    public static void setAutoSwitchLineEnabled(Context context, boolean enable) {
        setEnabled(context, KEY_AUTO_SWITCH_LINE, enable);
    }

    // === 斗鱼 H5《魔法骑士》挂机助手 ===

    public static boolean isMagicKnightEnabled() {
        return isEnabled(KEY_MK_ENABLED, DEFAULT_MK_ENABLED);
    }

    public static int getMagicKnightPreset() {
        return getMagicKnightPreset(null);
    }

    public static int getMagicKnightPreset(Context context) {
        SharedPreferences prefs = getPrefs(context);
        int raw = prefs != null ? prefs.getInt(KEY_MK_PRESET, DEFAULT_MK_PRESET) : DEFAULT_MK_PRESET;
        return Math.max(0, Math.min(3, raw));
    }

    public static void setMagicKnightPreset(Context context, int preset) {
        SharedPreferences prefs = getPrefs(context);
        if (prefs != null) {
            prefs.edit().putInt(KEY_MK_PRESET, Math.max(0, Math.min(3, preset))).apply();
        }
    }

    public static boolean isMagicKnightAutoMove() {
        return isEnabled(KEY_MK_AUTO_MOVE, DEFAULT_MK_AUTO_MOVE);
    }

    public static int getMagicKnightAvoidRadius() {
        return getMagicKnightAvoidRadius(null);
    }

    public static int getMagicKnightAvoidRadius(Context context) {
        SharedPreferences prefs = getPrefs(context);
        int raw = prefs != null ? prefs.getInt(KEY_MK_AVOID_RADIUS, DEFAULT_MK_AVOID_RADIUS) : DEFAULT_MK_AVOID_RADIUS;
        return clampInt(raw, MIN_MK_AVOID_RADIUS, MAX_MK_AVOID_RADIUS);
    }

    public static void setMagicKnightAvoidRadius(Context context, int radius) {
        SharedPreferences prefs = getPrefs(context);
        if (prefs != null) {
            prefs.edit().putInt(KEY_MK_AVOID_RADIUS, clampInt(radius, MIN_MK_AVOID_RADIUS, MAX_MK_AVOID_RADIUS)).apply();
        }
    }

    public static boolean isMagicKnightAutoSkill() {
        return isEnabled(KEY_MK_AUTO_SKILL, DEFAULT_MK_AUTO_SKILL);
    }

    public static boolean isMagicKnightAutoOpenBox() {
        return isEnabled(KEY_MK_AUTO_OPEN_BOX, DEFAULT_MK_AUTO_OPEN_BOX);
    }

    public static boolean isMagicKnightAutoSwitchHero() {
        return isEnabled(KEY_MK_AUTO_SWITCH_HERO, DEFAULT_MK_AUTO_SWITCH_HERO);
    }

    public static boolean isMagicKnightPaceEnabled() {
        return isEnabled(KEY_MK_PACE, DEFAULT_MK_PACE);
    }

    public static String getMagicKnightRoomId() {
        return getMagicKnightRoomId(null);
    }

    public static String getMagicKnightRoomId(Context context) {
        SharedPreferences prefs = getPrefs(context);
        String raw = prefs != null ? prefs.getString(KEY_MK_ROOM_ID, DEFAULT_MK_ROOM_ID) : DEFAULT_MK_ROOM_ID;
        if (raw == null || raw.trim().isEmpty()) {
            return DEFAULT_MK_ROOM_ID;
        }
        return raw.trim();
    }

    public static void setMagicKnightRoomId(Context context, String rid) {
        SharedPreferences prefs = getPrefs(context);
        if (prefs != null) {
            String val = (rid == null || rid.trim().isEmpty()) ? DEFAULT_MK_ROOM_ID : rid.trim();
            prefs.edit().putString(KEY_MK_ROOM_ID, val).apply();
        }
    }

    // === 斗鱼 H5《大西瓜》挂机助手 ===

    public static boolean isWatermelonEnabled() {
        return isEnabled(KEY_WM_ENABLED, DEFAULT_WM_ENABLED);
    }

    public static boolean isWatermelonAutoRun() {
        return isEnabled(KEY_WM_AUTO_RUN, DEFAULT_WM_AUTO_RUN);
    }

    public static boolean isWatermelonFeedOn() {
        return isEnabled(KEY_WM_FEED, DEFAULT_WM_FEED);
    }

    public static int getWatermelonFeedLevel() {
        return getWatermelonFeedLevel(null);
    }

    public static int getWatermelonFeedLevel(Context context) {
        SharedPreferences prefs = getPrefs(context);
        int raw = prefs != null ? prefs.getInt(KEY_WM_FEED_LEVEL, DEFAULT_WM_FEED_LEVEL) : DEFAULT_WM_FEED_LEVEL;
        return clampInt(raw, MIN_WM_FEED_LEVEL, MAX_WM_FEED_LEVEL);
    }

    public static void setWatermelonFeedLevel(Context context, int level) {
        SharedPreferences prefs = getPrefs(context);
        if (prefs != null) {
            prefs.edit().putInt(KEY_WM_FEED_LEVEL, clampInt(level, MIN_WM_FEED_LEVEL, MAX_WM_FEED_LEVEL)).apply();
        }
    }

    public static boolean isWatermelonMergeOn() {
        return isEnabled(KEY_WM_MERGE, DEFAULT_WM_MERGE);
    }

    public static boolean isWatermelonSweepOn() {
        return isEnabled(KEY_WM_SWEEP, DEFAULT_WM_SWEEP);
    }

    public static boolean isWatermelonRealHammerOn() {
        return isEnabled(KEY_WM_REAL_HAMMER, DEFAULT_WM_REAL_HAMMER);
    }

    public static boolean isWatermelonSpendCoins() {
        return isEnabled(KEY_WM_SPEND_COINS, DEFAULT_WM_SPEND_COINS);
    }

    // === 斗鱼 H5《保卫鱼娘》挂机助手 ===

    public static boolean isGuardFishEnabled() {
        return isEnabled(KEY_GF_ENABLED, DEFAULT_GF_ENABLED);
    }

    // === 斗鱼 H5《麻友消消消》 ===

    public static boolean isMahjongEnabled() {
        return isEnabled(KEY_MJ_ENABLED, DEFAULT_MJ_ENABLED);
    }

    public static boolean isGuardFishAutoRun() {
        return isEnabled(KEY_GF_AUTO_RUN, DEFAULT_GF_AUTO_RUN);
    }

    public static int getGuardFishSkillMode() {
        return getGuardFishSkillMode(null);
    }

    public static int getGuardFishSkillMode(Context context) {
        SharedPreferences prefs = getPrefs(context);
        int raw = prefs != null ? prefs.getInt(KEY_GF_SKILL_MODE, DEFAULT_GF_SKILL_MODE) : DEFAULT_GF_SKILL_MODE;
        return (raw == GF_SKILL_OFF || raw == GF_SKILL_RANDOM || raw == GF_SKILL_SCORE) ? raw : DEFAULT_GF_SKILL_MODE;
    }

    public static void setGuardFishSkillMode(Context context, int mode) {
        SharedPreferences prefs = getPrefs(context);
        if (prefs != null) {
            int v = (mode == GF_SKILL_OFF || mode == GF_SKILL_RANDOM || mode == GF_SKILL_SCORE) ? mode : DEFAULT_GF_SKILL_MODE;
            prefs.edit().putInt(KEY_GF_SKILL_MODE, v).apply();
        }
    }

    public static boolean isGuardFishClaimOn() {
        return isEnabled(KEY_GF_CLAIM, DEFAULT_GF_CLAIM);
    }

    public static boolean isGuardFishCoinPlay() {
        return isEnabled(KEY_GF_COIN_PLAY, DEFAULT_GF_COIN_PLAY);
    }

    // === 保卫鱼娘 · 引擎数值层 ===

    public static int getGuardFishDmgPct(Context context) {
        SharedPreferences prefs = getPrefs(context);
        int raw = prefs != null ? prefs.getInt(KEY_GF_DMG_PCT, DEFAULT_GF_DMG_PCT) : DEFAULT_GF_DMG_PCT;
        return clampInt(raw, MIN_GF_DMG_PCT, MAX_GF_DMG_PCT);
    }

    public static void setGuardFishDmgPct(Context context, int pct) {
        SharedPreferences prefs = getPrefs(context);
        if (prefs != null) {
            prefs.edit().putInt(KEY_GF_DMG_PCT, clampInt(pct, MIN_GF_DMG_PCT, MAX_GF_DMG_PCT)).apply();
        }
    }

    public static boolean isGuardFishLockHp() {
        return isEnabled(KEY_GF_LOCK_HP, DEFAULT_GF_LOCK_HP);
    }

    public static boolean isGuardFishOneHit() {
        return isEnabled(KEY_GF_ONE_HIT, DEFAULT_GF_ONE_HIT);
    }

    public static int getGuardFishAtkPct(Context context) {
        SharedPreferences prefs = getPrefs(context);
        int raw = prefs != null ? prefs.getInt(KEY_GF_ATK_PCT, DEFAULT_GF_ATK_PCT) : DEFAULT_GF_ATK_PCT;
        return clampInt(raw, MIN_GF_ATK_PCT, MAX_GF_ATK_PCT);
    }

    public static void setGuardFishAtkPct(Context context, int pct) {
        SharedPreferences prefs = getPrefs(context);
        if (prefs != null) {
            prefs.edit().putInt(KEY_GF_ATK_PCT, clampInt(pct, MIN_GF_ATK_PCT, MAX_GF_ATK_PCT)).apply();
        }
    }

    public static int getGuardFishEnemySpdPct(Context context) {
        SharedPreferences prefs = getPrefs(context);
        int raw = prefs != null ? prefs.getInt(KEY_GF_ENEMY_SPD_PCT, DEFAULT_GF_ENEMY_SPD_PCT) : DEFAULT_GF_ENEMY_SPD_PCT;
        return clampInt(raw, MIN_GF_ENEMY_SPD_PCT, MAX_GF_ENEMY_SPD_PCT);
    }

    public static void setGuardFishEnemySpdPct(Context context, int pct) {
        SharedPreferences prefs = getPrefs(context);
        if (prefs != null) {
            prefs.edit().putInt(KEY_GF_ENEMY_SPD_PCT, clampInt(pct, MIN_GF_ENEMY_SPD_PCT, MAX_GF_ENEMY_SPD_PCT)).apply();
        }
    }

    private static int sanitizeFollowAllSort(int sort) {
        return (sort == 2 || sort == 3 || sort == 4) ? sort : DEFAULT_FOLLOW_SORT;
    }

    private static int sanitizeFollowLiveSort(int sort) {
        return (sort >= 1 && sort <= 4) ? sort : DEFAULT_FOLLOW_SORT;
    }

    public static int getFollowAllSort(Context context) {
        SharedPreferences prefs = getPrefs(context);
        int raw = prefs != null ? prefs.getInt(KEY_FOLLOW_ALL_SORT, DEFAULT_FOLLOW_SORT) : DEFAULT_FOLLOW_SORT;
        return sanitizeFollowAllSort(raw);
    }

    public static void setFollowAllSort(Context context, int sort) {
        SharedPreferences prefs = getPrefs(context);
        if (prefs != null) {
            prefs.edit().putInt(KEY_FOLLOW_ALL_SORT, sanitizeFollowAllSort(sort)).commit();
        }
    }

    public static int getFollowLiveSort(Context context) {
        SharedPreferences prefs = getPrefs(context);
        int raw = prefs != null ? prefs.getInt(KEY_FOLLOW_LIVE_SORT, DEFAULT_FOLLOW_SORT) : DEFAULT_FOLLOW_SORT;
        return sanitizeFollowLiveSort(raw);
    }

    public static void setFollowLiveSort(Context context, int sort) {
        SharedPreferences prefs = getPrefs(context);
        if (prefs != null) {
            prefs.edit().putInt(KEY_FOLLOW_LIVE_SORT, sanitizeFollowLiveSort(sort)).commit();
        }
    }
}
