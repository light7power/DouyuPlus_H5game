# DouyuPlus 1.0.13（fork 发布版）

基于上游 [`ysl-ovo/DouyuPlus`](https://github.com/ysl-ovo/DouyuPlus) `ff7f7ba`，GPL-3.0。

## 本版新增

**跨域 iframe 网络层注入**——《麻友消消消》终于有面板了。

上一版（1.0.12）的「注入诊断」显示：打开游戏时 WebView 导航只有

```
https://www.douyu.com/pages/dy-game-middleware?appid=dy7gdiqvmukc3&rid=<房间号>
```

没有任何 `soomigame.com` 记录。这说明斗鱼用自家域的「游戏中介壳页」承载该游戏，游戏本体在壳页的**跨域 iframe** 里——`evaluateJavascript` 只能作用于主 frame，跨域 iframe 的 document 按同源策略拿不到，所以 DOM 注入必然失效。

1.0.13 改为在 `shouldInterceptRequest` 里拦截 `mjrelease/index.html` 文档请求：自己抓原文 → 把引擎与面板内联进 `</body>` 之前 → 以 `WebResourceResponse` 返回。脚本因此在 **iframe 自己的上下文**里执行。

## 安全性

- 抓取失败（超时 / 非 200 / 解析异常）一律 `return null`，交回 WebView 原样加载，游戏不会因装了模块而打不开。
- 改写只发生在 URL 含 `mjrelease/index.html` 的文档请求，其它页面（含三款旧游戏）完全不动。
- 页面无 CSP，内联脚本不被拦；脚本内 `</script>` 已转义为 `<\/script>`。
- 原文按 URL 缓存 120s，`Accept-Encoding: identity`，遇 gzip 按 `1f 8b` 魔数解一层。

## 验证

1. 重进直播间 → 打开麻友消消消 → 等 2~3 秒，游戏画面右上角出现「消消消设置」胶囊。
2. 仍无面板：设置页「注入诊断」应出现一条 `mjrelease/index.html` 记录；`adb logcat -s DouyuPlus_H5Injector` 应见 `shouldInterceptRequest hooked` 与 `html rewritten (iframe inject)`。

## 安装

- 签名与上游不同，**先卸载上游版本再安装**。
- versionCode 14 / versionName 1.0.13，minSdk 26。
- 支持 LSPosed 与 NPatch 内嵌注入。

## 完整改动（相对上游 ff7f7ba）

- 新增 `hooks/H5ScriptInjector.java`：通用 H5 注入层（PageSpec / ResourceRule / 双套 shouldInterceptRequest / 导航诊断）。
- 新增 `hooks/H5HtmlRewriter.java`：纯字符串 HTML 改写，零 Android 依赖，可 JVM 单测。
- 新增 `hooks/{MagicKnight,Watermelon,GuardFish,Mahjong}Hook.java` 与对应 `assets/*.js`：四款小游戏助手。
- `DouyuPlusConfig.java`：四个开关（`enable_magic_knight` / `enable_watermelon` / `enable_guard_fish` / `enable_mahjong`）。
- `HookEntry.java`：按开关分发。
- `views/SettingsDialog.java`：四个游戏分组（总开关 / 重载 / 注入诊断）。
- `README.md` + `NOTICE`：fork 声明、GPL-3.0 署名与修改说明。
