# DouyuPlus 1.0.14（fork 发布版）

基于上游 [`ysl-ovo/DouyuPlus`](https://github.com/ysl-ovo/DouyuPlus) `ff7f7ba`，GPL-3.0。

## 本版新增

**《麻友消消消》引擎 v1.1 —— 特殊牌优先 + 清场不再漏牌。**

v1 的自动消除只认普通三消，把道具牌和主播头像牌都当成了"不参与三消的杂牌"跳掉，结果是：
道具牌永远躺在盘上没人点（时钟不加秒、闪电不消组），主播头像牌又因为单张不成三而一直不动。
两处一起改掉。

### 三级出手优先级

引擎每步先算一遍棋盘的三分类，再按顺序出手：

| 顺序 | 类别 | 真实字段依据（官方 `assets/main/index.393bb.js`） | 效果 |
| --- | --- | --- | --- |
| ① | 道具牌 | `token.pickup` 存在；`MODEL_TYPE_CLOCK="clock"`、`MODEL_TYPE_LIGHTNING="lightningBolt"` | 点它触发 `applyPickup()`：时钟 `timer.add(10)`，闪电 `removeCompleteTriples(1,true)` 自动消一组，其余类型只移除自身 |
| ② | 主播头像牌 | `isWeekly(itemId)` → `modelTypes.get(Math.floor(itemId))==="weekly"`，贴图在 `cardItems/streamers/` | `select()` 走 `isWeekly` 分支，**单张即消耗**、不进收集槽、并记 `noteWeeklyClears` 周任务 |
| ③ | 普通三消 | `itemId` 分组，收集槽已有同名牌 + 棋盘剩余 ≥3 才出手 | 同 v1 逻辑未变 |

面板新增两个流程开关：**「优先吃道具（时钟/闪电）」**、**「优先消主播头像牌」**，默认开、可单独关。

### 一键清场包含特殊牌

v1 清场只做了一件事：

```js
snap.board.filter(t => !t.pickup).map(t => t.tokenId)   // 排除道具牌
s.removeBoardTokens(ids)
```

而官方 `removeBoardTokens` 内部第一句就是 `if (token.pickup) return 0` —— 道具牌本来就会被跳过。所以 v1 的"清场"实际上只在普通牌里生效，道具牌和头像牌永远留在盘上。

v1.1 的 `clearBoard()` 改成三段：

1. 逐个 `s.select(tokenId)` 吃掉全部道具牌，让 `applyPickup()` 真正执行；
2. 逐个 `s.select(tokenId)` 吃掉全部头像牌，单张即消并记周任务；
3. 剩下的普通牌走 `removeBoardTokens()` 批量移除；
4. 最后对未完成目标按剩余数量补记一次官方 `goals.recordMatch()`，再 `finish("goals_complete")`，结算/奖励/上报全部走游戏自己的链路。

返回文案也改成可见账目：`清场：道具 N / 头像 N / 普通 N 张`。

### 面板与诊断

- 状态区新增一行 **「道具 / 头像牌」**，实时显示盘上还有几张特殊牌；
- 标题版本号 v1.0 → v1.1；
- 「探测」新增 `modelTypes` 抽样输出与前 4 张道具牌的 `itemId=类型(pickup值)`，异常时可当场核对类型表是否被游戏改过。

## 安全性

- 所有判定只用官方包真实字段（`pickup` / `modelTypes` / `isWeekly`），没有任何按名字正则猜的逻辑；
- 两个新开关默认开但都可在面板关，关掉即退回 v1 行为；
- 清场仍只调用官方公开的方法（`select` / `removeBoardTokens` / `recordMatch` / `finish`），不改游戏内部状态机；
- 选牌失败逐个 `try/catch` 并写日志，一张失败不影响后续牌。

## 验证

1. 进入麻友消消消，面板「道具 / 头像牌」应显示非零数字（例如 `道具2 头像3`）；
2. 开启自动消除，第一手应落在时钟/闪电牌上，日志显示 `吃道具`；
3. 点「一键清场」，返回 `清场：道具 2 / 头像 3 / 普通 41 张`，盘面应清空并正常弹结算。

## 安装

- 与 1.0.13 同一签名（SHA-256 `c845f1c5…610e0183`），**可直接覆盖安装 1.0.13**；
- versionCode 15 / versionName 1.0.14，minSdk 26；
- 支持 LSPosed 与 NPatch 内嵌注入。

## 本版改动文件

- `app/src/main/assets/mahjong_engine.js`：v1.1，新增 `modelTypeOf` / `isWeeklyTile` / `classify` / `pickToken`，重写 `autoStep` 与 `clearBoard`，扩展 `status` / `probe`。
- `app/src/main/assets/mahjong.js`：新增两个流程开关、「道具 / 头像牌」状态行，标题 v1.1。
- `app/build.gradle`：versionCode 15 / versionName 1.0.14。
- `README.md`：补三级优先级与清场含特殊牌的说明，版本表新增 1.0.14 行。
