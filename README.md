> **这是 [`ysl-ovo/DouyuPlus`](https://github.com/ysl-ovo/DouyuPlus) 的 fork（派生版），基于上游 commit [`ff7f7ba`](https://github.com/ysl-ovo/DouyuPlus/commit/ff7f7ba)。**
>
> - 授权：上游采用 **GPL-3.0**，本 fork 同样以 **GPL-3.0** 授权；原始代码版权归 ysl-ovo 及上游贡献者所有，本 fork 的修改部分版权归 light7power 所有（见 [NOTICE](NOTICE)）。
> - 分发要求：再分发本 fork（无论源码还是 APK）必须保留 GPL-3.0、保留本 README 与 NOTICE，并提供完整对应源码。
> - 签名差异：本 fork 使用自建 keystore 签名，**与上游 APK 签名不同，不能覆盖安装**，需先卸载上游版本再安装。
> - 本 fork 新增内容集中在四款 H5 小游戏助手与「跨域 iframe 网络层注入」，详见 [本 fork 的改动](#本-fork-的改动相对上游-ff7f7ba)。

# DouyuPlus (斗鱼Plus)

基于 Xposed 框架的斗鱼客户端（适配 8.2.1.0）增强模块，推荐搭配 NPatch 免 Root 注入使用。

---

## 功能特性

- **内置可视化设置面板**：
  - 在「我的」页面做左上角点击 **斗鱼Plus** 图标即可实时开关各项增强功能。
- **画质增强**：
  - 进入直播间自动切换最高画质；
  - 自适应画质增强（运行时动态注入高通 SGSR 1.0 + AMD CAS 超分辨率算法）。
- **弹幕增强**：
  - 解锁所有直播间的弹幕「+1」功能；
  - 解除「+1」 CD 冷却限制；
  - 连击重复弹幕自动合并（`xN`）；
  - 去除弹幕装扮；
  - 发送弹幕自动追加隐形零宽字符后缀，防止重复弹幕限制。
- **纯净去广告与精简**：
  - 秒跳开屏广告；
  - 移除直播间右下角/侧边轮播广告、活动挂件及带货推荐入口；
  - 净化首页推荐流穿插广告；
  - 支持隐藏底部栏中间发帖「+」号、自定义启动默认页、替换娱乐页为**关注页**。
- **其他体验优化**：
  - 拦截官方版本升级强弹窗与后台静默下载；
  - 极速降载优化（精简后台弱网探测与预加载）；
  - 适配横屏全宽显示。
- **《魔法骑士》H5 挂机助手**（移植自 [DouyuMagicKnight](https://github.com/spingday97/DouyuMagicKnight)）：
  - 打开斗鱼内「魔法骑士」活动页时自动注入挂机脚本，弹出悬浮助手面板；
  - 自动开始/续战、自动选卡（按圣光/雷电/火球等优先级）、自动走位避怪、自动吸掉落、自动开箱、自动轮换英雄；
  - 加成力度四档预设（原版 / 轻度 / 推荐 / 强力），局间节奏控制，房间号可自定义；
  - 注入兜底：命中活动页 URL 后按 1.5s / 4s / 8s 复检面板是否存在，缺失自动补注。
- **《大西瓜》H5 挂机助手**（移植自 [DouyuWatermelon](https://github.com/spingday97/DouyuWatermelon)）：
  - 打开斗鱼内「大西瓜」活动页（`vibe-lab-act202607-game`）自动注入挂机脚本；
  - 自动开跑/续局、自动喂养到目标等级、自动直合、清扫器敲 L10、L11 走真锤、可关西瓜币消耗；
  - 与《魔法骑士》共用同一套 WebView 注入器，脚本配置通过改写 `CFG` 默认值下发。
- **《保卫鱼娘》H5 挂机助手**（移植自 [douyu-guard-fish](https://github.com/qlingzzmm01/douyu-guard-fish)）：
  - 打开斗鱼内「保卫鱼娘」活动页（`vibe-lab-act202606-game`，路径 `/mine`）自动注入挂机脚本；
  - 原项目是 Windows 端 Python + Playwright 桌面机器人，这里把页面侧逻辑重写为纯 DOM 状态机：
    自动开挑战 → 技能三选一（一键随机 / 按评分）→ 开始战斗 → 领宝箱 → 结算续场；
  - 免费用尽自动停（可选银币续打，默认关）；付费弹窗与「刷新」只做哨兵，绝不点击；
  - 引擎数值层 v2（默认全关，按 `act202606-game` 线上包反编译校正）：接管真实方法
    `_dealDamage`（伤害倍率 / 秒杀）、`_resolveAttackSpeedMul`（攻速，冷却下限 0.2s）、
    `_updateEnemyMovement`（怪物移速，对 `pathProgress` 增量缩比）、`_checkEnemiesReachedCore`（锁血），
    另有「本关清屏」：抬 `clearScreenBossHp` 后调 `applyClearScreen()`；面板带「探测」导出真实字段。
- **《麻友消消消》H5 三消助手**（本 fork 自研，无上游脚本可移植）：
  - 打开斗鱼内「麻友消消消」游戏页自动注入挂机与数值面板；
  - 该游戏跑在 `www.douyu.com/pages/dy-game-middleware` 壳页的**跨域 iframe**（`chess-res-c.soomigame.com/mjrelease`）里，
    主 frame 的 `evaluateJavascript` 触达不到子文档，因此走**网络层改写**：拦截 `mjrelease/index.html`
    文档请求，把脚本内联进 `</body>` 前再返回；
  - 游戏是 Cocos Creator 3.8.8 的 canvas 三消，页面几乎没有可点 DOM，所以不写 DOM 状态机，
    直接接管官方运行时 `MatchSession / MatchTimer / MatchCollector / MatchGoal / Match3DController`
    （类与方法取自官方包 `assets/main/index.393bb.js`，1.2MB 未混淆）；
  - 自动消除按**三级优先级**出手（v1.1 起）：
    ① 道具牌（时钟 `clock` / 闪电 `lightningBolt`）—— 点它就是官方 `applyPickup()`，时钟 +10 秒、闪电自动消一组，
    不吃掉就一直躺在盘上，道具等于全废；
    ② 主播头像牌（`weekly`，贴图路径 `cardItems/streamers/`）—— 官方 `select()` 的 `isWeekly()` 分支单张即消耗、
    不进收集槽并记周任务，因此不等三张；
    ③ 普通三消（收集槽已有同名牌 + 棋盘剩余 ≥3 才出手）；
  - 自动点结算弹窗、自动复活、锁时间、收集槽扩容（7 / 10 / 12 / 20）；
  - **自动下一关**（v1.3 起）：通关后在结算页 `PopView`（与官方 `resultPopupOpened()` 同一判定路径）
    按三级顺序定位主按钮 —— ① 按钮自身的节点名/文案命中白名单；② 文案挂在 `Label` 子节点上时，
    **从文案节点向上找真正的按钮**再触发（真机 1.0.16 探测只扫到 `close`，主按钮并不带标准 `cc.Button`，正是这条起作用）；
    ③ 兜底扫全场景里的「下一关」文案。白名单 `next / continue / confirm / ok / 下一关 / 继续`，
    黑名单 `close / return_home / home / back / ad / 广告 / revive / 复活 / double / 双倍 / 领取`，黑名单优先 ——
    宁可停在结算页也不点广告、复活、返回首页；
  - **开局 N 秒自动清场**（v1.2）：秒数面板可填 1~180，检测到新 session 后开始计时，到点自动清一次场；
    与「自动下一关」同开即「进关 → 清场 → 下一关」连刷（是否适合连刷由你自己判断）；
  - 一键清场**包含特殊牌**：逐个 `select()` 吃掉道具牌与头像牌（官方 `removeBoardTokens` 内部
    `if (token.pickup) return 0` 会跳过道具牌，只批量移除普通牌是清不干净的），再走官方 `finish("goals_complete")` 结算；
  - 面板在游戏页右侧，收起为「消消消设置」胶囊；**拖标题栏可移动面板、拖胶囊可移动胶囊**，
    位置记在 `localStorage`（`mj_pos_v1` / `mj_pos_pill_v1`），面板高度按拖动后的位置自适应，
    内容超出在面板内部滚动，不会再被屏幕底部裁掉；配置存 `localStorage["mj_cfg_v1"]`，数值默认全关，
    两个流程开关「优先吃道具」「优先消主播头像牌」默认可关。

---

## 使用方法

> 本 fork 已在斗鱼 **8.2.7.0** 上实测（上游适配基线为 8.2.1.0）；下载请用**本仓库**的 Releases，
> 本 fork 的 APK 使用独立签名，与上游 APK 不能互相覆盖安装。

### 推荐：使用 NPatch 免 Root 注入（无需 Root）

1. 下载斗鱼官方 `8.2.1.0` 安装包与 [Releases](https://github.com/light7power/DouyuPlus_H5game/releases) 中的最新模块 APK；
2. 安装并打开 [NPatch](https://github.com/7723mod/NPatch)；
3. 选择斗鱼安装包，嵌入 DouyuPlus 模块，配置选择模块并打包安装即可。

### 方式二：LSPosed 模块（需 Root）

1. 在 [Releases](https://github.com/light7power/DouyuPlus_H5game/releases) 下载并安装模块；
2. 打开 LSPosed 启用模块，作用域勾选「斗鱼」；
3. 强行停止斗鱼客户端后重新打开即可生效。

---

## 编译构建

```bash
cd DouyuPlus
./gradlew assembleRelease
```
编译产物位于 `DouyuPlus/app/build/outputs/apk/release/`。

---

## 项目结构

```text
├── DouyuPlus/                # Xposed 模块主工程 (Android Studio / Gradle)
│   ├── app/src/main/java/io/github/ysl_ovo/douyuplus/
│   │   ├── HookEntry.java    # 模块入口
│   │   └── hooks/            # 核心 Hook（画质、弹幕、去广告、防更新）
│   │                         # + H5ScriptInjector / H5HtmlRewriter 注入层
│   │                         # + MagicKnight / Watermelon / GuardFish / Mahjong 四款小游戏
│   ├── app/src/main/assets/  # 注入到小游戏页面的脚本（*.js，面板与引擎数值层）
│   └── gradlew               # Gradle 编译 Wrapper
├── docs/                     # Release 正文与说明
└── .github/workflows/        # GitHub Actions 自动化 CI 构建工作流
```

---

---

## 本 fork 的改动（相对上游 `ff7f7ba`）

版本线：`1.0.5` → `1.0.14`（versionCode 8 → 15），五个版本各自可独立安装验证。

| 版本 | 内容 |
| --- | --- |
| 1.0.5 / 1.0.6 | 《魔法骑士》独立助手面板；《大西瓜》并入同一注入器 |
| 1.0.7 ~ 1.0.10 | 《保卫鱼娘》助手：DOM 流程层 + 引擎数值层 v2（按线上包反编译校正真实方法名，全部数值默认关闭） |
| 1.0.11 | 《麻友消消消》：静态逆向 `assets/main/index.393bb.js`（1.2MB，未混淆）后接管官方运行时 `MatchSession / MatchTimer / MatchCollector / MatchGoal / Match3DController`，面板 + 引擎 v1 |
| 1.0.12 | 补齐 WebView 加载入口（`loadUrl` 三签名、`loadDataWithBaseURL`、`onPageFinished` 兜底）＋设置页「注入诊断」 |
| 1.0.13 | **跨域 iframe 网络层注入**：拦截 `mjrelease/index.html` 文档请求，把脚本内联进 `</body>` 前再以 `WebResourceResponse` 返回 |
| 1.0.14 | 《麻友消消消》引擎 v1.1：三级优先级（道具牌 → 主播头像牌 `weekly` → 普通三消）；一键清场改为逐个 `select()` 吃道具/头像牌再批量移普通牌，面板新增两个流程开关与「道具 / 头像牌」状态行 |
| 1.0.15 | 麻友面板可拖动（标题栏拖面板、胶囊可拖）、位置记忆、高度随位置自适应 + 内部滚动，状态值单行省略不再撑开面板 |
| 1.0.16 | 麻友引擎 v1.2：自动下一关（结算页主按钮定位）、开局 N 秒自动清场（1~180s 可填）；新增 `tools/verify-mahjong-engine.js` 回归验证（mock 官方字段跑「道具→头像→普通」与清场顺序） |
| 1.0.17 | 麻友引擎 v1.3：结算页主按钮改为「按钮名/文案 → 向上找真实按钮 → 全场景兜底」三级定位，修复真机上 `PopView` 只有 `close` 时自动下一关失效；「探测」改为输出 PopView 子节点、可点节点（含文案）与文案锚点路径 |

技术要点：

- **注入器**（`hooks/H5ScriptInjector.java`）：统一管理页面特征（`PageSpec`）与资源改写规则（`ResourceRule`），支持系统 WebView 与 X5 两套 `shouldInterceptRequest` 签名。
- **HTML 改写**（`hooks/H5HtmlRewriter.java`）：纯字符串处理、零 Android 依赖，可脱离设备做 JVM 单测；抓取失败自动退回原始加载，不阻断游戏。
- **数值层铁律**：所有数值项必须来自官方线上包反编译出的真实类/方法/字段，且面板默认全部关闭；禁止按字段名正则瞎猜。
- **面板位置**：玩法设置放在**游戏页内**（右侧抽屉面板 / 悬浮胶囊），模块设置页只保留「总开关 + 重载 + 注入诊断」。

---
## 免责声明

本项目仅供个人学习与技术交流使用，严禁用于任何商业用途；斗鱼及其相关商标与客户端知识产权均归武汉斗鱼网络科技有限公司所有。

> 关于授权的一点说明：本仓库以 GPL-3.0 分发，GPL-3.0 本身不限制商业使用。上文「严禁用于任何商业用途」是上游 README 的原有表述，应理解为对**斗鱼客户端、游戏内资产及相关商标**的使用建议（这些不归本项目作者授权），不构成对本项目代码的额外许可限制。若你打算商业使用本项目代码，请以 GPL-3.0 条款为准，并自行评估商标与平台协议风险。
