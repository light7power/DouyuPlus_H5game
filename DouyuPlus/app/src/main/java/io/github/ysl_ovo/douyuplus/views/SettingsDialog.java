package io.github.ysl_ovo.douyuplus.views;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.os.Process;
import android.text.InputType;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import io.github.ysl_ovo.douyuplus.BuildConfig;
import io.github.ysl_ovo.douyuplus.DouyuPlusConfig;
import io.github.ysl_ovo.douyuplus.TestRunner;
import io.github.ysl_ovo.douyuplus.hooks.DanmuMergeHook;
import io.github.ysl_ovo.douyuplus.hooks.GuardFishHook;
import io.github.ysl_ovo.douyuplus.hooks.H5ScriptInjector;
import io.github.ysl_ovo.douyuplus.hooks.MagicKnightHook;
import io.github.ysl_ovo.douyuplus.hooks.MahjongHook;
import io.github.ysl_ovo.douyuplus.hooks.WatermelonHook;

/**
 * 斗鱼Plus 现代分组卡片设置弹窗，统一支持浅色与深色模式。
 */
public final class SettingsDialog {
    private SettingsDialog() {}

    public interface OnChoiceSelectedListener {
        void onSelected(int index);
    }

    public interface OnBooleanChangedListener {
        void onChanged(boolean newValue);
    }

    public interface OnIntChangedListener {
        void onChanged(int newValue);
    }

    public static void show(final Activity activity, final ClassLoader classLoader, final Runnable onDismissCallback) {
        if (activity == null || activity.isFinishing()) return;

        final boolean isDark = SettingsTheme.isDarkMode(activity, classLoader);
        final SettingsTheme.Palette p = SettingsTheme.of(isDark);

        final Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setCanceledOnTouchOutside(true);

        int strokePx = Math.max(1, dp(activity, 1));
        float outerRadius = dpF(activity, 18);
        float innerRadius = dpF(activity, 17);

        LinearLayout outerFrame = new LinearLayout(activity);
        outerFrame.setOrientation(LinearLayout.VERTICAL);
        outerFrame.setBackground(SettingsTheme.roundedRect(p.dialogBg, outerRadius, strokePx, p.cardStroke));
        outerFrame.setPadding(strokePx, strokePx, strokePx, strokePx);

        LinearLayout innerContainer = new LinearLayout(activity);
        innerContainer.setOrientation(LinearLayout.VERTICAL);
        innerContainer.setBackground(SettingsTheme.roundedRect(p.dialogBg, innerRadius, 0, Color.TRANSPARENT));
        innerContainer.setClipToOutline(true);
        outerFrame.addView(innerContainer, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        // 1. 固定顶栏
        innerContainer.addView(buildHeader(activity, p, dialog));
        innerContainer.addView(createDivider(activity, p, 0));

        // 2. 底部操作栏引用容器（供交互项更新待重启状态）
        final FooterHolder footerHolder = new FooterHolder();

        // 3. 可滚动分组卡片主体
        final MaxHeightScrollView scrollView = new MaxHeightScrollView(activity);
        scrollView.setVerticalScrollBarEnabled(false);
        scrollView.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scrollView.setFillViewport(false);

        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);
        int hPad = dp(activity, 14);
        body.setPadding(hPad, dp(activity, 8), hPad, dp(activity, 14));
        scrollView.addView(body, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        // 分组一：界面与导航
        LinearLayout navCard = addSection(activity, body, p, "界面与导航");
        addSwitchItem(
                activity, navCard, p,
                "强制平板宽屏与横屏",
                "解锁大屏 4 列网格、传感器横屏与直播间全屏铺满",
                DouyuPlusConfig.KEY_PAD_MODE, false, true, footerHolder, null
        );
        addSwitchItem(
                activity, navCard, p,
                "底栏「关注」直达直播中",
                "底栏第 2 项替换为「关注」并默认定位至直播中",
                DouyuPlusConfig.KEY_HOME_FOLLOW_TAB, true, true, footerHolder, null
        );
        addSwitchItem(
                activity, navCard, p,
                "隐藏底栏中间「+」号",
                "移除开播/发布按钮，剩余 4 项均匀居中分布",
                DouyuPlusConfig.KEY_HIDE_BOTTOM_PLUS, DouyuPlusConfig.DEFAULT_HIDE_BOTTOM_PLUS, true, footerHolder, null
        );
        final String[] startPageItems = new String[]{
                "首页 (默认推荐)",
                "关注 (直达直播中)",
                "动态",
                "我的"
        };
        addChoiceItem(
                activity, navCard, p,
                "启动默认落地页",
                "打开斗鱼后直接进入所选底栏页面",
                getStartPageText(DouyuPlusConfig.getDefaultStartPage(activity)),
                new ChoiceOpener() {
                    @Override
                    public void open(final TextView valueTv) {
                        int current = DouyuPlusConfig.getDefaultStartPage(activity);
                        showChoiceDialog(activity, p, "选择启动默认落地页", startPageItems, current, new OnChoiceSelectedListener() {
                            @Override
                            public void onSelected(int which) {
                                DouyuPlusConfig.setDefaultStartPage(activity, which);
                                valueTv.setText(getStartPageText(which));
                                footerHolder.markRestartRequired(activity, p);
                                Toast.makeText(activity, "已设置为: " + startPageItems[which], Toast.LENGTH_SHORT).show();
                            }
                        });
                    }
                }
        );

        // 分组二：播放与画质
        LinearLayout playCard = addSection(activity, body, p, "播放与画质");
        final String[] qualityItems = new String[]{
                "关闭自动切换",
                "仅在 WiFi 下生效 (推荐)",
                "任何网络均生效 (消耗流量)"
        };
        addChoiceItem(
                activity, playCard, p,
                "自动最高画质",
                "进房自动切最高清晰度，智能避开钻粉且尊重手动切换",
                getQualityModeText(DouyuPlusConfig.getAutoQualityMode(activity)),
                new ChoiceOpener() {
                    @Override
                    public void open(final TextView valueTv) {
                        int current = DouyuPlusConfig.getAutoQualityMode(activity);
                        showChoiceDialog(activity, p, "选择自动最高画质模式", qualityItems, current, new OnChoiceSelectedListener() {
                            @Override
                            public void onSelected(int which) {
                                DouyuPlusConfig.setAutoQualityMode(activity, which);
                                valueTv.setText(getQualityModeText(which));
                                Toast.makeText(activity, "已设置为: " + qualityItems[which], Toast.LENGTH_SHORT).show();
                            }
                        });
                    }
                }
        );
        addSwitchItem(
                activity, playCard, p,
                "进房自动切换备用线路",
                "避开默认主线，优先切至非 RTC 的高权重备用线路",
                DouyuPlusConfig.KEY_AUTO_SWITCH_LINE, DouyuPlusConfig.DEFAULT_AUTO_SWITCH_LINE, false, footerHolder, null
        );
        addSwitchItem(
                activity, playCard, p,
                "自适应画质增强 (SGSR + CAS)",
                "解锁全房间画质增强与强度滑块，低清超分、高清锐化",
                DouyuPlusConfig.KEY_AI_STRENGTHEN, true, true, footerHolder, null
        );

        // 分组三：弹幕体验
        LinearLayout danmuCard = addSection(activity, body, p, "弹幕体验");
        addSwitchItem(
                activity, danmuCard, p,
                "全屏弹幕纯净模式",
                "去除炫彩气泡、粉丝牌前缀、贵族特效与头尾挂件",
                DouyuPlusConfig.KEY_DANMU_CLEAN, true, true, footerHolder, null
        );
        final LinearLayout mergeOptionsWrap = new LinearLayout(activity);
        mergeOptionsWrap.setOrientation(LinearLayout.VERTICAL);
        mergeOptionsWrap.setVisibility(
                DouyuPlusConfig.isEnabled(activity, DouyuPlusConfig.KEY_DANMU_MERGE, true)
                        ? View.VISIBLE
                        : View.GONE
        );

        addSwitchItem(
                activity, danmuCard, p,
                "重复飘屏弹幕合并 (xN)",
                "合并屏幕上重复弹幕并在末尾显示连击计数",
                DouyuPlusConfig.KEY_DANMU_MERGE, true, true, footerHolder,
                new OnBooleanChangedListener() {
                    @Override
                    public void onChanged(boolean newValue) {
                        mergeOptionsWrap.setVisibility(newValue ? View.VISIBLE : View.GONE);
                    }
                }
        );

        addSliderItem(
                activity, mergeOptionsWrap, p,
                "连击下标大小",
                "乘号与连击数相对弹幕本体的大小比例（即时生效）",
                DouyuPlusConfig.MIN_DANMU_MERGE_SUB_SCALE,
                DouyuPlusConfig.MAX_DANMU_MERGE_SUB_SCALE,
                5,
                DouyuPlusConfig.getDanmuMergeSubScale(activity),
                "%",
                new OnIntChangedListener() {
                    @Override
                    public void onChanged(int newValue) {
                        DouyuPlusConfig.setDanmuMergeSubScale(activity, newValue);
                        DanmuMergeHook.refreshActiveMergedDanmaku();
                    }
                }
        );
        addSliderItem(
                activity, mergeOptionsWrap, p,
                "连击整体膨胀系数",
                "连击递增时弹幕整体字号的放大倍率，0% 为不放大",
                DouyuPlusConfig.MIN_DANMU_MERGE_EXPAND_FACTOR,
                DouyuPlusConfig.MAX_DANMU_MERGE_EXPAND_FACTOR,
                10,
                DouyuPlusConfig.getDanmuMergeExpandFactor(activity),
                "%",
                new OnIntChangedListener() {
                    @Override
                    public void onChanged(int newValue) {
                        DouyuPlusConfig.setDanmuMergeExpandFactor(activity, newValue);
                        DanmuMergeHook.refreshActiveMergedDanmaku();
                    }
                }
        );
        addSliderItem(
                activity, mergeOptionsWrap, p,
                "弹幕合并路程比例",
                "弹幕滑过屏幕前多少比例的路程内允许继续合并",
                DouyuPlusConfig.MIN_DANMU_MERGE_DISTANCE_RATIO,
                DouyuPlusConfig.MAX_DANMU_MERGE_DISTANCE_RATIO,
                5,
                DouyuPlusConfig.getDanmuMergeDistanceRatio(activity),
                "%",
                new OnIntChangedListener() {
                    @Override
                    public void onChanged(int newValue) {
                        DouyuPlusConfig.setDanmuMergeDistanceRatio(activity, newValue);
                    }
                }
        );
        danmuCard.addView(mergeOptionsWrap, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        addSwitchItem(
                activity, danmuCard, p,
                "弹幕防重复隐形后缀",
                "发送时自动追加零宽字符，避免相同弹幕被拦截",
                DouyuPlusConfig.KEY_DANMU_SUFFIX, true, true, footerHolder, null
        );
        addSwitchItem(
                activity, danmuCard, p,
                "解除弹幕 +1 冷却",
                "移除直播间弹幕复制 / +1 的 60 秒冷却限制",
                DouyuPlusConfig.KEY_ADD_ONE_NO_CD, true, true, footerHolder, null
        );

        // 分组三点五：斗鱼 H5《魔法骑士》挂机助手
        LinearLayout mkCard = addSection(activity, body, p, "魔法骑士挂机 (H5 小游戏)");
        addSwitchItem(
                activity, mkCard, p,
                "挂机助手总开关",
                "打开斗鱼「魔法骑士」活动页时自动注入脚本并弹出悬浮助手面板",
                DouyuPlusConfig.KEY_MK_ENABLED, DouyuPlusConfig.DEFAULT_MK_ENABLED, false, footerHolder, null
        );
        final String[] mkPresetItems = new String[]{
                "原版 (不改数值)",
                "轻度 (攻/血 x1.25)",
                "推荐 (攻/血 x1.4)",
                "强力 (攻/血 x2.0)"
        };
        addChoiceItem(
                activity, mkCard, p,
                "加成力度预设",
                "决定攻击力与生命值的倍率，档位越高越容易被服务端判定异常",
                getMkPresetText(DouyuPlusConfig.getMagicKnightPreset(activity)),
                new ChoiceOpener() {
                    @Override
                    public void open(final TextView valueTv) {
                        int current = DouyuPlusConfig.getMagicKnightPreset(activity);
                        showChoiceDialog(activity, p, "选择加成力度预设", mkPresetItems, current, new OnChoiceSelectedListener() {
                            @Override
                            public void onSelected(int which) {
                                DouyuPlusConfig.setMagicKnightPreset(activity, which);
                                valueTv.setText(getMkPresetText(which));
                                Toast.makeText(activity, "已设置为: " + mkPresetItems[which] + "，重进游戏页生效", Toast.LENGTH_SHORT).show();
                            }
                        });
                    }
                }
        );
        addSwitchItem(
                activity, mkCard, p,
                "自动走位与避怪",
                "战斗内自动绕圈走位，与敌人和弹幕保持安全距离",
                DouyuPlusConfig.KEY_MK_AUTO_MOVE, DouyuPlusConfig.DEFAULT_MK_AUTO_MOVE, false, footerHolder, null
        );
        addSliderItem(
                activity, mkCard, p,
                "避怪安全半径",
                "自动走位时与敌人保持的距离，越大越保守（仅自动走位开启时生效）",
                DouyuPlusConfig.MIN_MK_AVOID_RADIUS,
                DouyuPlusConfig.MAX_MK_AVOID_RADIUS,
                20,
                DouyuPlusConfig.getMagicKnightAvoidRadius(activity),
                "",
                new OnIntChangedListener() {
                    @Override
                    public void onChanged(int newValue) {
                        DouyuPlusConfig.setMagicKnightAvoidRadius(activity, newValue);
                    }
                }
        );
        addSwitchItem(
                activity, mkCard, p,
                "自动选卡（技能）",
                "升级时按「圣光/雷电/火球/飞刀…」优先级自动挑选技能卡",
                DouyuPlusConfig.KEY_MK_AUTO_SKILL, DouyuPlusConfig.DEFAULT_MK_AUTO_SKILL, false, footerHolder, null
        );
        addSwitchItem(
                activity, mkCard, p,
                "自动开箱与吸掉落",
                "自动开启结算宝箱，并把远处掉落物吸到身边拾取",
                DouyuPlusConfig.KEY_MK_AUTO_OPEN_BOX, DouyuPlusConfig.DEFAULT_MK_AUTO_OPEN_BOX, false, footerHolder, null
        );
        addSwitchItem(
                activity, mkCard, p,
                "自动轮换英雄",
                "每若干局结束后自动更换英雄，避免单一英雄刷太久",
                DouyuPlusConfig.KEY_MK_AUTO_SWITCH_HERO, DouyuPlusConfig.DEFAULT_MK_AUTO_SWITCH_HERO, false, footerHolder, null
        );
        addSwitchItem(
                activity, mkCard, p,
                "局间节奏控制",
                "在局与局之间插入停顿与长休息，模拟真人节奏、降低风控概率",
                DouyuPlusConfig.KEY_MK_PACE, DouyuPlusConfig.DEFAULT_MK_PACE, false, footerHolder, null
        );
        addActionItem(
                activity, mkCard, p,
                "挂机房间号",
                "脚本按该房间号的分享链接进入活动页，默认 11921577",
                DouyuPlusConfig.getMagicKnightRoomId(activity),
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        showMkRoomIdDialog(activity, p);
                    }
                }
        );
        addActionItem(
                activity, mkCard, p,
                "应用配置并重载游戏页",
                "脚本只在页面加载时读取配置，改完开关点这里让已打开的游戏页重新加载",
                "重载",
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        int hit = MagicKnightHook.reloadActiveGamePages();
                        Toast.makeText(activity,
                                hit > 0 ? ("已重载 " + hit + " 个游戏页，新配置生效") : "未检测到已打开的游戏页，请先进活动页",
                                Toast.LENGTH_SHORT).show();
                    }
                }
        );

        // 分组三点六：斗鱼 H5《大西瓜》挂机助手
        LinearLayout wmCard = addSection(activity, body, p, "大西瓜挂机 (H5 小游戏)");
        addSwitchItem(
                activity, wmCard, p,
                "挂机助手总开关",
                "打开斗鱼「大西瓜」活动页时自动注入脚本并弹出挂机面板",
                DouyuPlusConfig.KEY_WM_ENABLED, DouyuPlusConfig.DEFAULT_WM_ENABLED, false, footerHolder, null
        );
        addSwitchItem(
                activity, wmCard, p,
                "自动开跑 / 续局",
                "不用手动点开始，结算后自动续下一局（脚本的 autoRun）",
                DouyuPlusConfig.KEY_WM_AUTO_RUN, DouyuPlusConfig.DEFAULT_WM_AUTO_RUN, false, footerHolder, null
        );
        addSwitchItem(
                activity, wmCard, p,
                "自动喂养",
                "按设定等级自动把水果喂到目标等级再落子",
                DouyuPlusConfig.KEY_WM_FEED, DouyuPlusConfig.DEFAULT_WM_FEED, false, footerHolder, null
        );
        addSliderItem(
                activity, wmCard, p,
                "喂养目标等级",
                "自动喂养要喂到的水果等级，越高越费时间",
                DouyuPlusConfig.MIN_WM_FEED_LEVEL,
                DouyuPlusConfig.MAX_WM_FEED_LEVEL,
                1,
                DouyuPlusConfig.getWatermelonFeedLevel(activity),
                " 级",
                new OnIntChangedListener() {
                    @Override
                    public void onChanged(int newValue) {
                        DouyuPlusConfig.setWatermelonFeedLevel(activity, newValue);
                    }
                }
        );
        addSwitchItem(
                activity, wmCard, p,
                "自动直合",
                "相邻同级水果自动合并，减少手动拖拽",
                DouyuPlusConfig.KEY_WM_MERGE, DouyuPlusConfig.DEFAULT_WM_MERGE, false, footerHolder, null
        );
        addSwitchItem(
                activity, wmCard, p,
                "清扫器（敲 L10）",
                "用假锤清扫第 10 级水果，腾出下落空间",
                DouyuPlusConfig.KEY_WM_SWEEP, DouyuPlusConfig.DEFAULT_WM_SWEEP, false, footerHolder, null
        );
        addSwitchItem(
                activity, wmCard, p,
                "L11 走真锤",
                "遇到第 11 级水果时改用真锤，失败按脚本策略退场",
                DouyuPlusConfig.KEY_WM_REAL_HAMMER, DouyuPlusConfig.DEFAULT_WM_REAL_HAMMER, false, footerHolder, null
        );
        addSwitchItem(
                activity, wmCard, p,
                "允许消耗西瓜币",
                "续局时允许花西瓜币（脚本默认每局 2 币），关掉则只用免费次数",
                DouyuPlusConfig.KEY_WM_SPEND_COINS, DouyuPlusConfig.DEFAULT_WM_SPEND_COINS, false, footerHolder, null
        );
        addActionItem(
                activity, wmCard, p,
                "应用配置并重载游戏页",
                "改完开关点这里让已打开的大西瓜页面重新加载，新配置才会生效",
                "重载",
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        int hit = WatermelonHook.reloadActiveGamePages();
                        Toast.makeText(activity,
                                hit > 0 ? ("已重载 " + hit + " 个游戏页，新配置生效") : "未检测到已打开的大西瓜页面，请先进活动页",
                                Toast.LENGTH_SHORT).show();
                    }
                }
        );

        // 分组三点七：斗鱼 H5《保卫鱼娘》挂机助手（功能全部在页面面板里）
        LinearLayout gfCard = addSection(activity, body, p, "保卫鱼娘挂机 (H5 小游戏)");
        addSwitchItem(
                activity, gfCard, p,
                "挂机助手总开关",
                "打开斗鱼「保卫鱼娘」活动页（/mine）时自动注入脚本并弹出挂机面板；模块只负责进页面，所有玩法开关都在页面面板里",
                DouyuPlusConfig.KEY_GF_ENABLED, DouyuPlusConfig.DEFAULT_GF_ENABLED, false, footerHolder, null
        );
        addActionItem(
                activity, gfCard, p,
                "所有设置都在游戏页右侧面板",
                "面板里可直接改：自动开跑 / 技能策略 / 自动领宝箱 / 银币续打 / 伤害倍率 / 锁血 / 秒杀 / 我方攻速 / 怪物移速，" +
                        "外加「清屏本关」「探测引擎」；改动即时生效并存进页面 localStorage。点右侧按钮重载页面",
                "重载",
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        int hit = GuardFishHook.reloadActiveGamePages();
                        Toast.makeText(activity,
                                hit > 0 ? ("已重载 " + hit + " 个游戏页") : "未检测到已打开的鱼娘页面，请先进活动页",
                                Toast.LENGTH_SHORT).show();
                    }
                }
        );
        // 分组三点八：斗鱼 H5《麻友消消消》三消小游戏（功能全部在页面面板里）
        LinearLayout mjCard = addSection(activity, body, p, "麻友消消消 (H5 三消小游戏)");
        addSwitchItem(
                activity, mjCard, p,
                "消消消助手总开关",
                "打开斗鱼「麻友消消消」页面（chess-res-c.soomigame.com/mjrelease）时注入面板；" +
                        "模块只负责进页面，自动消除 / 锁时间 / 收集槽 / 无限复活 / 一键清场 全在页面右侧面板里",
                DouyuPlusConfig.KEY_MJ_ENABLED, DouyuPlusConfig.DEFAULT_MJ_ENABLED, false, footerHolder, null
        );
        addActionItem(
                activity, mjCard, p,
                "所有设置都在游戏页右侧面板",
                "面板里可直接改：自动消除 / 自动点结算 / 无限复活 / 锁时间 / 收集槽容量(7~20) / 出牌间隔，" +
                        "外加「探测」「一键清场」「关数值」；改动即时生效并存进页面 localStorage。点右侧按钮重载页面",
                "重载",
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        int hit = MahjongHook.reloadActiveGamePages();
                        Toast.makeText(activity,
                                hit > 0 ? ("已重载 " + hit + " 个游戏页") : "未检测到已打开的消消消页面，请先进活动页",
                                Toast.LENGTH_SHORT).show();
                    }
                }
        );

        addActionItem(
                activity, mjCard, p,
                "注入诊断（看不到面板时点这里）",
                "列出已注册的页面特征与最近 30 次 WebView 导航地址；如果里面没有 soomigame 的记录，" +
                        "说明斗鱼没走被 hook 的加载方法，或模块没在该进程生效",
                "查看",
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        new AlertDialog.Builder(activity)
                                .setTitle("H5 注入诊断")
                                .setMessage(H5ScriptInjector.recentUrlsText())
                                .setPositiveButton("知道了", null)
                                .show();
                    }
                }
        );
        // 分组四：净化与省电
        LinearLayout cleanCard = addSection(activity, body, p, "净化与省电");
        addSwitchItem(
                activity, cleanCard, p,
                "去除全站广告与挂件",
                "拦截开屏/信息流广告、青少年弹窗、直播间挂件与带货入口",
                DouyuPlusConfig.KEY_AD_BLOCK, true, true, footerHolder, null
        );
        addSwitchItem(
                activity, cleanCard, p,
                "后台省电与遥测净化",
                "禁用 Bugly、友盟、神策埋点、神盾扫描与后台保活服务",
                DouyuPlusConfig.KEY_PERFORMANCE, true, true, footerHolder, null
        );

        // 分组五：调试与日志（默认折叠）
        addCollapsibleDebugSection(activity, body, scrollView, p, footerHolder);

        innerContainer.addView(scrollView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        // 4. 固定底栏
        innerContainer.addView(createDivider(activity, p, 0));
        innerContainer.addView(buildFooter(activity, p, dialog, footerHolder));

        dialog.setContentView(outerFrame);

        if (onDismissCallback != null) {
            dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
                @Override
                public void onDismiss(DialogInterface d) {
                    onDismissCallback.run();
                }
            });
        }

        configureDialogWindow(activity, dialog, p, 0.92f, 440);
        dialog.show();
    }

    private static View buildHeader(final Activity activity, SettingsTheme.Palette p, final Dialog dialog) {
        LinearLayout header = new LinearLayout(activity);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setBackgroundColor(p.headerBg);
        header.setPadding(dp(activity, 18), dp(activity, 13), dp(activity, 14), dp(activity, 13));

        ImageView iconIv = new ImageView(activity);
        DouyuPlusIconDrawable icon = new DouyuPlusIconDrawable();
        icon.setIconColor(p.accent);
        iconIv.setImageDrawable(icon);
        int iconSize = dp(activity, 22);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(iconSize, iconSize);
        iconLp.rightMargin = dp(activity, 10);
        header.addView(iconIv, iconLp);

        TextView titleTv = new TextView(activity);
        titleTv.setText("斗鱼Plus 设置");
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        titleTv.setTypeface(Typeface.DEFAULT_BOLD);
        titleTv.setTextColor(p.textPrimary);
        titleTv.setSingleLine(true);
        header.addView(titleTv);

        TextView verChip = new TextView(activity);
        verChip.setText("v" + BuildConfig.VERSION_NAME);
        verChip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        verChip.setTypeface(Typeface.DEFAULT_BOLD);
        verChip.setTextColor(p.accent);
        verChip.setBackground(SettingsTheme.roundedRect(p.accentSoftBg, dpF(activity, 999), 0, Color.TRANSPARENT));
        verChip.setPadding(dp(activity, 7), dp(activity, 2), dp(activity, 7), dp(activity, 2));
        verChip.setSingleLine(true);
        LinearLayout.LayoutParams chipLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        chipLp.leftMargin = dp(activity, 8);
        header.addView(verChip, chipLp);

        View spacer = new View(activity);
        header.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1.0f));

        TextView closeBtn = new TextView(activity);
        closeBtn.setText("✕");
        closeBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        closeBtn.setTextColor(p.closeBtnIcon);
        closeBtn.setGravity(Gravity.CENTER);
        closeBtn.setContentDescription("关闭");
        closeBtn.setClickable(true);
        closeBtn.setFocusable(true);
        int closeSize = dp(activity, 30);
        closeBtn.setBackground(SettingsTheme.rippleRoundedRect(p.closeBtnBg, p.ripple, dpF(activity, 15)));
        closeBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });
        header.addView(closeBtn, new LinearLayout.LayoutParams(closeSize, closeSize));

        return header;
    }

    private static View buildFooter(
            final Activity activity,
            final SettingsTheme.Palette p,
            final Dialog dialog,
            final FooterHolder holder
    ) {
        LinearLayout footer = new LinearLayout(activity);
        footer.setOrientation(LinearLayout.VERTICAL);
        footer.setBackgroundColor(p.headerBg);
        footer.setPadding(dp(activity, 16), dp(activity, 10), dp(activity, 16), dp(activity, 12));

        TextView statusTv = new TextView(activity);
        statusTv.setText("部分选项修改后需重启斗鱼生效");
        statusTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        statusTv.setTextColor(p.textMuted);
        statusTv.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams statusLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        statusLp.bottomMargin = dp(activity, 10);
        footer.addView(statusTv, statusLp);

        LinearLayout btnRow = new LinearLayout(activity);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setGravity(Gravity.CENTER_VERTICAL);

        int btnHeight = dp(activity, 40);
        float btnRadius = dpF(activity, 10);

        TextView cancelBtn = new TextView(activity);
        cancelBtn.setText("关闭");
        cancelBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        cancelBtn.setTypeface(Typeface.DEFAULT_BOLD);
        cancelBtn.setTextColor(p.secondaryBtnText);
        cancelBtn.setGravity(Gravity.CENTER);
        cancelBtn.setClickable(true);
        cancelBtn.setFocusable(true);
        cancelBtn.setBackground(SettingsTheme.rippleRoundedRect(p.secondaryBtnBg, p.ripple, btnRadius));
        cancelBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });
        LinearLayout.LayoutParams cancelLp = new LinearLayout.LayoutParams(0, btnHeight, 1.0f);
        cancelLp.rightMargin = dp(activity, 10);
        btnRow.addView(cancelBtn, cancelLp);

        TextView restartBtn = new TextView(activity);
        restartBtn.setText("重启应用");
        restartBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        restartBtn.setTypeface(Typeface.DEFAULT_BOLD);
        restartBtn.setTextColor(p.accent);
        restartBtn.setGravity(Gravity.CENTER);
        restartBtn.setClickable(true);
        restartBtn.setFocusable(true);
        restartBtn.setBackground(SettingsTheme.rippleRoundedRect(p.accentSoftBg, p.ripple, btnRadius));
        restartBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
                Toast.makeText(activity, "正在重启斗鱼以应用配置...", Toast.LENGTH_SHORT).show();
                restartApp(activity);
            }
        });
        LinearLayout.LayoutParams restartLp = new LinearLayout.LayoutParams(0, btnHeight, 1.0f);
        btnRow.addView(restartBtn, restartLp);

        footer.addView(btnRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        holder.statusTv = statusTv;
        holder.cancelBtn = cancelBtn;
        holder.restartBtn = restartBtn;

        return footer;
    }

    private static LinearLayout addSection(Context ctx, LinearLayout root, SettingsTheme.Palette p, String title) {
        TextView sectionTv = new TextView(ctx);
        sectionTv.setText(title);
        sectionTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        sectionTv.setTypeface(Typeface.DEFAULT_BOLD);
        sectionTv.setTextColor(p.sectionTitle);
        sectionTv.setPadding(dp(ctx, 4), dp(ctx, 10), dp(ctx, 4), dp(ctx, 6));
        root.addView(sectionTv);

        int strokePx = Math.max(1, dp(ctx, 1));
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(SettingsTheme.roundedRect(p.cardBg, dpF(ctx, 14), strokePx, p.cardStroke));
        card.setClipToOutline(true);
        root.addView(card, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        return card;
    }

    private static void addSwitchItem(
            final Context ctx,
            LinearLayout card,
            SettingsTheme.Palette p,
            String title,
            String desc,
            final String prefKey,
            boolean defaultVal,
            final boolean requiresRestart,
            final FooterHolder footerHolder,
            final OnBooleanChangedListener extraListener
    ) {
        appendDividerIfNeeded(ctx, card, p);

        LinearLayout row = createRowContainer(ctx, p);
        LinearLayout textCol = createTextColumn(ctx, p, title, desc);

        LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f);
        textLp.rightMargin = dp(ctx, 12);
        row.addView(textCol, textLp);

        final Switch sw = SettingsTheme.createStyledSwitch(ctx, p);
        sw.setChecked(DouyuPlusConfig.isEnabled(ctx, prefKey, defaultVal));
        sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                DouyuPlusConfig.setEnabled(ctx, prefKey, isChecked);
                if (extraListener != null) {
                    extraListener.onChanged(isChecked);
                }
                if (requiresRestart && footerHolder != null) {
                    footerHolder.markRestartRequired(ctx, p);
                }
            }
        });
        row.addView(sw);

        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                sw.toggle();
            }
        });

        card.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
    }

    private interface ChoiceOpener {
        void open(TextView valueTv);
    }

    private static void addChoiceItem(
            Context ctx,
            LinearLayout card,
            SettingsTheme.Palette p,
            String title,
            String desc,
            String initialValue,
            final ChoiceOpener opener
    ) {
        appendDividerIfNeeded(ctx, card, p);

        LinearLayout row = createRowContainer(ctx, p);
        LinearLayout textCol = createTextColumn(ctx, p, title, desc);

        LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f);
        textLp.rightMargin = dp(ctx, 12);
        row.addView(textCol, textLp);

        final TextView valueTv = new TextView(ctx);
        valueTv.setText(initialValue);
        valueTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        valueTv.setTypeface(Typeface.DEFAULT_BOLD);
        valueTv.setTextColor(p.accent);
        valueTv.setSingleLine(true);
        valueTv.setBackground(SettingsTheme.roundedRect(p.accentSoftBg, dpF(ctx, 8), 0, Color.TRANSPARENT));
        valueTv.setPadding(dp(ctx, 8), dp(ctx, 4), dp(ctx, 8), dp(ctx, 4));
        row.addView(valueTv);

        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                opener.open(valueTv);
            }
        });

        card.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
    }

    private static void addActionItem(
            Context ctx,
            LinearLayout card,
            SettingsTheme.Palette p,
            String title,
            String desc,
            String actionText,
            View.OnClickListener onClick
    ) {
        appendDividerIfNeeded(ctx, card, p);

        LinearLayout row = createRowContainer(ctx, p);
        LinearLayout textCol = createTextColumn(ctx, p, title, desc);

        LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f);
        textLp.rightMargin = dp(ctx, 12);
        row.addView(textCol, textLp);

        TextView actionTv = new TextView(ctx);
        actionTv.setText(actionText);
        actionTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        actionTv.setTypeface(Typeface.DEFAULT_BOLD);
        actionTv.setTextColor(p.accent);
        actionTv.setSingleLine(true);
        actionTv.setBackground(SettingsTheme.roundedRect(p.accentSoftBg, dpF(ctx, 8), 0, Color.TRANSPARENT));
        actionTv.setPadding(dp(ctx, 8), dp(ctx, 4), dp(ctx, 8), dp(ctx, 4));
        row.addView(actionTv);

        row.setOnClickListener(onClick);

        card.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
    }

    private static void addSliderItem(
            Context ctx,
            LinearLayout container,
            SettingsTheme.Palette p,
            String title,
            String desc,
            final int minVal,
            final int maxVal,
            final int step,
            int initialVal,
            final String unit,
            final OnIntChangedListener listener
    ) {
        container.addView(createDivider(ctx, p, dp(ctx, 14)));

        LinearLayout block = new LinearLayout(ctx);
        block.setOrientation(LinearLayout.VERTICAL);
        block.setPadding(dp(ctx, 14), dp(ctx, 10), dp(ctx, 14), dp(ctx, 8));

        LinearLayout topRow = new LinearLayout(ctx);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout textCol = createTextColumn(ctx, p, title, desc);
        LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f);
        textLp.rightMargin = dp(ctx, 12);
        topRow.addView(textCol, textLp);

        int clampedInit = Math.max(minVal, Math.min(maxVal, initialVal));
        final TextView valueTv = new TextView(ctx);
        valueTv.setText(clampedInit + unit);
        valueTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        valueTv.setTypeface(Typeface.DEFAULT_BOLD);
        valueTv.setTextColor(p.accent);
        valueTv.setSingleLine(true);
        valueTv.setBackground(SettingsTheme.roundedRect(p.accentSoftBg, dpF(ctx, 8), 0, Color.TRANSPARENT));
        valueTv.setPadding(dp(ctx, 8), dp(ctx, 3), dp(ctx, 8), dp(ctx, 3));
        topRow.addView(valueTv);

        block.addView(topRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        int safeStep = Math.max(1, step);
        int maxSteps = Math.max(1, (maxVal - minVal) / safeStep);
        int initProgress = Math.max(0, Math.min(maxSteps, Math.round((clampedInit - minVal) / (float) safeStep)));

        SeekBar seekBar = SettingsTheme.createStyledSeekBar(ctx, p);
        seekBar.setMax(maxSteps);
        seekBar.setProgress(initProgress);
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                int val = Math.min(maxVal, minVal + progress * safeStep);
                valueTv.setText(val + unit);
                if (fromUser && listener != null) {
                    listener.onChanged(val);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar sb) {}

            @Override
            public void onStopTrackingTouch(SeekBar sb) {}
        });

        LinearLayout.LayoutParams seekLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        seekLp.topMargin = dp(ctx, 4);
        block.addView(seekBar, seekLp);

        container.addView(block, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
    }

    private static void addCollapsibleDebugSection(
            final Activity activity,
            LinearLayout body,
            final ScrollView scrollView,
            final SettingsTheme.Palette p,
            final FooterHolder footerHolder
    ) {
        int strokePx = Math.max(1, dp(activity, 1));
        LinearLayout debugCard = new LinearLayout(activity);
        debugCard.setOrientation(LinearLayout.VERTICAL);
        debugCard.setBackground(SettingsTheme.roundedRect(p.cardBg, dpF(activity, 14), strokePx, p.cardStroke));
        debugCard.setClipToOutline(true);

        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        cardLp.topMargin = dp(activity, 12);

        // 可点击折叠头
        LinearLayout headerRow = createRowContainer(activity, p);
        LinearLayout titleCol = new LinearLayout(activity);
        titleCol.setOrientation(LinearLayout.VERTICAL);

        TextView titleTv = new TextView(activity);
        titleTv.setText("调试与日志");
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        titleTv.setTypeface(Typeface.DEFAULT_BOLD);
        titleTv.setTextColor(p.textPrimary);
        titleCol.addView(titleTv);

        TextView subTv = new TextView(activity);
        subTv.setText("运行日志收集与一键导出");
        subTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        subTv.setTextColor(p.textSecondary);
        subTv.setPadding(0, dp(activity, 2), 0, 0);
        titleCol.addView(subTv);

        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f);
        titleLp.rightMargin = dp(activity, 8);
        headerRow.addView(titleCol, titleLp);

        final TextView stateTv = new TextView(activity);
        stateTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        stateTv.setTypeface(Typeface.DEFAULT_BOLD);
        boolean initialDebug = DouyuPlusConfig.isEnabled(activity, DouyuPlusConfig.KEY_DEBUG_MODE, false);
        updateDebugStateLabel(stateTv, p, initialDebug);
        headerRow.addView(stateTv);

        final ImageView arrowIv = new ImageView(activity);
        arrowIv.setImageDrawable(SettingsTheme.createChevronDrawable(activity, p.textMuted, false));
        int arrowSize = dp(activity, 14);
        LinearLayout.LayoutParams arrowLp = new LinearLayout.LayoutParams(arrowSize, arrowSize);
        arrowLp.leftMargin = dp(activity, 6);
        headerRow.addView(arrowIv, arrowLp);

        debugCard.addView(headerRow);

        // 折叠内容区（默认收起）
        final View topDivider = createDivider(activity, p, dp(activity, 14));
        topDivider.setVisibility(View.GONE);
        debugCard.addView(topDivider);

        final LinearLayout contentWrap = new LinearLayout(activity);
        contentWrap.setOrientation(LinearLayout.VERTICAL);
        contentWrap.setVisibility(View.GONE);

        addSwitchItem(
                activity, contentWrap, p,
                "开启调试模式",
                "内存中环形记录最近 600 条模块日志（零磁盘写入）",
                DouyuPlusConfig.KEY_DEBUG_MODE, false, true, footerHolder,
                new OnBooleanChangedListener() {
                    @Override
                    public void onChanged(boolean newValue) {
                        updateDebugStateLabel(stateTv, p, newValue);
                        if (newValue) {
                            TestRunner.startLogCollectorIfNeeded();
                        }
                    }
                }
        );
        addActionItem(
                activity, contentWrap, p,
                "导出调试日志",
                "复制设备信息、功能开关与运行日志到剪贴板",
                "复制 ›",
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        TestRunner.copyDebugLogsToClipboard(activity);
                    }
                }
        );

        debugCard.addView(contentWrap);

        headerRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean expanding = contentWrap.getVisibility() != View.VISIBLE;
                int vis = expanding ? View.VISIBLE : View.GONE;
                topDivider.setVisibility(vis);
                contentWrap.setVisibility(vis);
                arrowIv.setImageDrawable(SettingsTheme.createChevronDrawable(activity, p.textMuted, expanding));
                if (expanding) {
                    scrollView.post(new Runnable() {
                        @Override
                        public void run() {
                            scrollView.fullScroll(View.FOCUS_DOWN);
                        }
                    });
                }
            }
        });

        body.addView(debugCard, cardLp);
    }

    private static void updateDebugStateLabel(TextView tv, SettingsTheme.Palette p, boolean enabled) {
        tv.setText(enabled ? "已开启" : "已关闭");
        tv.setTextColor(enabled ? p.accent : p.textMuted);
    }

    private static void showChoiceDialog(
            final Activity activity,
            SettingsTheme.Palette p,
            String title,
            String[] items,
            int selectedIndex,
            final OnChoiceSelectedListener listener
    ) {
        final Dialog choiceDialog = new Dialog(activity);
        choiceDialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        choiceDialog.setCanceledOnTouchOutside(true);

        int strokePx = Math.max(1, dp(activity, 1));
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(SettingsTheme.roundedRect(p.cardBg, dpF(activity, 16), strokePx, p.cardStroke));
        root.setPadding(dp(activity, 16), dp(activity, 16), dp(activity, 16), dp(activity, 14));

        TextView titleTv = new TextView(activity);
        titleTv.setText(title);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        titleTv.setTypeface(Typeface.DEFAULT_BOLD);
        titleTv.setTextColor(p.textPrimary);
        titleTv.setPadding(dp(activity, 4), 0, dp(activity, 4), dp(activity, 12));
        root.addView(titleTv);

        View topDiv = createDivider(activity, p, 0);
        LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1);
        divLp.bottomMargin = dp(activity, 8);
        root.addView(topDiv, divLp);

        for (int i = 0; i < items.length; i++) {
            final int index = i;
            final boolean selected = (i == selectedIndex);

            LinearLayout optionRow = new LinearLayout(activity);
            optionRow.setOrientation(LinearLayout.HORIZONTAL);
            optionRow.setGravity(Gravity.CENTER_VERTICAL);
            optionRow.setClickable(true);
            optionRow.setFocusable(true);
            optionRow.setPadding(dp(activity, 12), dp(activity, 12), dp(activity, 12), dp(activity, 12));
            optionRow.setBackground(SettingsTheme.rippleRoundedRect(
                    selected ? p.accentSoftBg : Color.TRANSPARENT,
                    p.ripple,
                    dpF(activity, 10)
            ));

            TextView labelTv = new TextView(activity);
            labelTv.setText(items[i]);
            labelTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            labelTv.setTypeface(selected ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            labelTv.setTextColor(selected ? p.accent : p.textPrimary);
            LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f);
            labelLp.rightMargin = dp(activity, 12);
            optionRow.addView(labelTv, labelLp);

            ImageView dotIv = new ImageView(activity);
            dotIv.setImageDrawable(SettingsTheme.createRadioDotDrawable(activity, p, selected));
            int dotSize = dp(activity, 20);
            optionRow.addView(dotIv, new LinearLayout.LayoutParams(dotSize, dotSize));

            optionRow.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    choiceDialog.dismiss();
                    if (listener != null) {
                        listener.onSelected(index);
                    }
                }
            });

            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            rowLp.bottomMargin = dp(activity, 4);
            root.addView(optionRow, rowLp);
        }

        TextView cancelBtn = new TextView(activity);
        cancelBtn.setText("取消");
        cancelBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        cancelBtn.setTypeface(Typeface.DEFAULT_BOLD);
        cancelBtn.setTextColor(p.secondaryBtnText);
        cancelBtn.setGravity(Gravity.CENTER);
        cancelBtn.setClickable(true);
        cancelBtn.setFocusable(true);
        cancelBtn.setBackground(SettingsTheme.rippleRoundedRect(p.secondaryBtnBg, p.ripple, dpF(activity, 10)));
        cancelBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                choiceDialog.dismiss();
            }
        });
        LinearLayout.LayoutParams cancelLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(activity, 40)
        );
        cancelLp.topMargin = dp(activity, 8);
        root.addView(cancelBtn, cancelLp);

        choiceDialog.setContentView(root);
        configureDialogWindow(activity, choiceDialog, p, 0.86f, 360);
        choiceDialog.show();
    }

    private static void configureDialogWindow(
            Activity activity,
            Dialog dialog,
            SettingsTheme.Palette p,
            float widthRatio,
            int maxWidthDp
    ) {
        Window win = dialog.getWindow();
        if (win == null) return;
        win.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        DisplayMetrics dm = activity.getResources().getDisplayMetrics();
        int width = Math.min((int) (dm.widthPixels * widthRatio), dp(activity, maxWidthDp));
        win.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
        win.setGravity(Gravity.CENTER);
        win.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        win.setDimAmount(p.isDark ? 0.65f : 0.45f);
    }

    private static LinearLayout createRowContainer(Context ctx, SettingsTheme.Palette p) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(ctx, 14), dp(ctx, 11), dp(ctx, 14), dp(ctx, 11));
        row.setClickable(true);
        row.setFocusable(true);
        row.setBackground(SettingsTheme.rippleOverlay(p.ripple, 0f));
        return row;
    }

    private static LinearLayout createTextColumn(Context ctx, SettingsTheme.Palette p, String title, String desc) {
        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);

        TextView titleTv = new TextView(ctx);
        titleTv.setText(title);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        titleTv.setTypeface(Typeface.DEFAULT_BOLD);
        titleTv.setTextColor(p.textPrimary);
        col.addView(titleTv);

        TextView descTv = new TextView(ctx);
        descTv.setText(desc);
        descTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        descTv.setTextColor(p.textSecondary);
        descTv.setLineSpacing(0f, 1.15f);
        descTv.setMaxLines(2);
        descTv.setEllipsize(TextUtils.TruncateAt.END);
        descTv.setPadding(0, dp(ctx, 3), 0, 0);
        col.addView(descTv);

        return col;
    }

    private static void appendDividerIfNeeded(Context ctx, LinearLayout card, SettingsTheme.Palette p) {
        if (card.getChildCount() > 0) {
            card.addView(createDivider(ctx, p, dp(ctx, 14)));
        }
    }

    private static View createDivider(Context ctx, SettingsTheme.Palette p, int horizontalInsetPx) {
        View div = new View(ctx);
        div.setBackgroundColor(p.divider);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1);
        lp.leftMargin = horizontalInsetPx;
        lp.rightMargin = horizontalInsetPx;
        div.setLayoutParams(lp);
        return div;
    }

    private static String getMkPresetText(int preset) {
        switch (preset) {
            case 0:
                return "原版";
            case 1:
                return "轻度";
            case 3:
                return "强力";
            case 2:
            default:
                return "推荐";
        }
    }

    /** 挂机房间号输入弹窗，沿用与设置面板一致的圆角卡片样式 */
    private static void showMkRoomIdDialog(final Activity activity, SettingsTheme.Palette p) {
        final Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setCanceledOnTouchOutside(true);

        int strokePx = Math.max(1, dp(activity, 1));
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(SettingsTheme.roundedRect(p.cardBg, dpF(activity, 16), strokePx, p.cardStroke));
        root.setPadding(dp(activity, 16), dp(activity, 16), dp(activity, 16), dp(activity, 14));

        TextView titleTv = new TextView(activity);
        titleTv.setText("挂机房间号");
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        titleTv.setTypeface(Typeface.DEFAULT_BOLD);
        titleTv.setTextColor(p.textPrimary);
        root.addView(titleTv);

        TextView descTv = new TextView(activity);
        descTv.setText("填自己的房间号（纯数字）。脚本据此拼出活动页链接，默认 11921577。");
        descTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        descTv.setTextColor(p.textSecondary);
        LinearLayout.LayoutParams descLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        descLp.topMargin = dp(activity, 6);
        descLp.bottomMargin = dp(activity, 10);
        root.addView(descTv, descLp);

        final EditText input = new EditText(activity);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setSingleLine(true);
        input.setText(DouyuPlusConfig.getMagicKnightRoomId(activity));
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        input.setTextColor(p.textPrimary);
        input.setHintTextColor(p.textMuted);
        input.setHint(DouyuPlusConfig.DEFAULT_MK_ROOM_ID);
        input.setBackground(SettingsTheme.roundedRect(p.accentSoftBg, dpF(activity, 10), 0, Color.TRANSPARENT));
        input.setPadding(dp(activity, 10), dp(activity, 8), dp(activity, 10), dp(activity, 8));
        root.addView(input, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        LinearLayout btnRow = new LinearLayout(activity);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(activity, 40)
        );
        rowLp.topMargin = dp(activity, 14);

        TextView cancelBtn = new TextView(activity);
        cancelBtn.setText("取消");
        cancelBtn.setGravity(Gravity.CENTER);
        cancelBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        cancelBtn.setTypeface(Typeface.DEFAULT_BOLD);
        cancelBtn.setTextColor(p.secondaryBtnText);
        cancelBtn.setClickable(true);
        cancelBtn.setFocusable(true);
        cancelBtn.setBackground(SettingsTheme.rippleRoundedRect(p.secondaryBtnBg, p.ripple, dpF(activity, 10)));
        cancelBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });
        btnRow.addView(cancelBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.0f));

        TextView saveBtn = new TextView(activity);
        saveBtn.setText("保存");
        saveBtn.setGravity(Gravity.CENTER);
        saveBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        saveBtn.setTypeface(Typeface.DEFAULT_BOLD);
        saveBtn.setTextColor(p.accent);
        saveBtn.setClickable(true);
        saveBtn.setFocusable(true);
        saveBtn.setBackground(SettingsTheme.rippleRoundedRect(p.accentSoftBg, p.ripple, dpF(activity, 10)));
        saveBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String rid = input.getText() != null ? input.getText().toString().trim() : "";
                if (TextUtils.isEmpty(rid)) {
                    Toast.makeText(activity, "房间号不能为空", Toast.LENGTH_SHORT).show();
                    return;
                }
                DouyuPlusConfig.setMagicKnightRoomId(activity, rid);
                Toast.makeText(activity, "房间号已保存: " + rid, Toast.LENGTH_SHORT).show();
                dialog.dismiss();
            }
        });
        LinearLayout.LayoutParams saveLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.0f);
        saveLp.leftMargin = dp(activity, 8);
        btnRow.addView(saveBtn, saveLp);

        root.addView(btnRow, rowLp);

        dialog.setContentView(root);
        configureDialogWindow(activity, dialog, p, 0.86f, 300);
        dialog.show();
    }

    private static String getQualityModeText(int mode) {
        switch (mode) {
            case DouyuPlusConfig.AUTO_QUALITY_WIFI_ONLY:
                return "仅 WiFi ›";
            case DouyuPlusConfig.AUTO_QUALITY_ALWAYS:
                return "任何网络 ›";
            case DouyuPlusConfig.AUTO_QUALITY_OFF:
            default:
                return "已关闭 ›";
        }
    }

    private static String getStartPageText(int page) {
        switch (page) {
            case DouyuPlusConfig.START_PAGE_FOLLOW:
                return "关注 ›";
            case DouyuPlusConfig.START_PAGE_DYNAMIC:
                return "动态 ›";
            case DouyuPlusConfig.START_PAGE_MINE:
                return "我的 ›";
            case DouyuPlusConfig.START_PAGE_HOME:
            default:
                return "首页 ›";
        }
    }

    private static void restartApp(Activity activity) {
        try {
            Intent intent = activity.getPackageManager()
                    .getLaunchIntentForPackage(activity.getPackageName());
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP
                        | Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                activity.startActivity(intent);
            }
            Process.killProcess(Process.myPid());
        } catch (Throwable ignored) {}
    }

    private static int dp(Context ctx, float dp) {
        return SettingsTheme.dp(ctx, dp);
    }

    private static float dpF(Context ctx, float dp) {
        return SettingsTheme.dpF(ctx, dp);
    }

    private static final class FooterHolder {
        TextView statusTv;
        TextView cancelBtn;
        TextView restartBtn;
        boolean restartRequired = false;

        void markRestartRequired(Context ctx, SettingsTheme.Palette p) {
            if (restartRequired) return;
            restartRequired = true;
            if (statusTv != null) {
                statusTv.setText("● 已有改动，重启斗鱼后生效");
                statusTv.setTextColor(p.accent);
            }
            if (cancelBtn != null) {
                cancelBtn.setText("稍后重启");
            }
            if (restartBtn != null) {
                restartBtn.setText("保存并重启");
                restartBtn.setTextColor(Color.WHITE);
                restartBtn.setBackground(SettingsTheme.rippleRoundedRect(
                        p.accent, p.accentPressed, SettingsTheme.dpF(ctx, 10)
                ));
            }
        }
    }

    private static final class MaxHeightScrollView extends ScrollView {
        MaxHeightScrollView(Context context) {
            super(context);
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            DisplayMetrics dm = getContext().getResources().getDisplayMetrics();
            int maxHeight = Math.max(SettingsTheme.dp(getContext(), 180), (int) (dm.heightPixels * 0.64f));
            int mode = MeasureSpec.getMode(heightMeasureSpec);
            int size = MeasureSpec.getSize(heightMeasureSpec);
            int clampedSize = (mode == MeasureSpec.UNSPECIFIED) ? maxHeight : Math.min(size, maxHeight);
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(clampedSize, MeasureSpec.AT_MOST));
        }
    }
}
