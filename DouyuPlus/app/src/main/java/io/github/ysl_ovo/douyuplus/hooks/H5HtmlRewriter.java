package io.github.ysl_ovo.douyuplus.hooks;

import java.util.Locale;

/**
 * H5 页面 HTML 改写器（纯字符串处理，不依赖 Android 类，方便在桌面上单独测试）。
 *
 * 用途：斗鱼把部分第三方域小游戏套在 www.douyu.com/pages/dy-game-middleware 壳页里，
 * 游戏自己跑在跨域 iframe 中。此时 WebView.evaluateJavascript 只能作用于主 frame，
 * 拿不到 iframe 里的 document，DOM 注入方式完全失效。
 * 唯一可行路径是在网络层改写 iframe 的文档：把脚本内联进 HTML 末尾，
 * 脚本就会在 iframe 自己的上下文里执行（面板、引擎都在游戏页内生效）。
 */
public final class H5HtmlRewriter {

    private H5HtmlRewriter() {
    }

    /**
     * 把 {@code script} 内联到 {@code html} 的 &lt;/body&gt; 之前。
     * 没有 body 结尾标签时追加到文档末尾（浏览器对未闭合 body 同样会执行后面的脚本）。
     */
    public static String inject(String html, String script) {
        if (html == null || html.isEmpty() || script == null || script.isEmpty()) {
            return html;
        }
        // 脚本里若出现 </script 会提前闭合标签，按 JS 字符串转义规则拆开
        String safe = script.replace("</script>", "<\\/script>").replace("</SCRIPT>", "<\\/script>");
        String tag = "<script>/*DouyuPlus*/" + safe + "</script>";
        int idx = html.toLowerCase(Locale.ROOT).lastIndexOf("</body>");
        if (idx < 0) {
            return html + tag;
        }
        return html.substring(0, idx) + tag + html.substring(idx);
    }

    /** 去掉 gzip 头（1f 8b）以便按文本处理 */
    public static boolean isGzip(byte[] data) {
        return data != null && data.length > 2 && (data[0] & 0xFF) == 0x1F && (data[1] & 0xFF) == 0x8B;
    }
}
