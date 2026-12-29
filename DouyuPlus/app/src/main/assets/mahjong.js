/* ============================================================================
 * 麻友消消消 · 页面内设置面板 v1.3
 *
 * 模块侧只下发「注入许可」(window.__MJ_CFG.engineOn)，玩法与数值全部在本面板：
 *   localStorage['mj_cfg_v1'] 存盘，改一项即时写回 window.__MJ_ENGINE.cfg，引擎 200ms 轮询热生效。
 * 合并顺序：脚本默认 ← 模块 __MJ_CFG ← 面板存盘值。
 * ========================================================================== */
(function () {
    'use strict';
    if (window.__MJ9_PANEL) { try { window.__MJ9_PANEL.show(); } catch (e) {} return; }

    var KEY = 'mj_cfg_v1';
    var DEFAULTS = {
        engineOn: true,
        autoMatch: true,
        autoPopup: true,
        autoRevive: false,
        eatPickup: true,     // 优先吃时钟/闪电等道具牌
        pickWeekly: true,    // 优先消主播头像牌
        autoNext: false,     // 通关后自动点「下一关」
        autoClear: false,    // 开局 N 秒后自动清场
        autoClearSec: 10,
        lockTime: false,
        slot: 7,
        interval: 220
    };

    // 与引擎共用 window.__MJ_CFG 同一个对象，避免面板改值引擎读不到
    var cfg = window.__MJ_CFG = window.__MJ_CFG || {};
    for (var d in DEFAULTS) { if (cfg[d] == null) { cfg[d] = DEFAULTS[d]; } }
    try {
        var saved = JSON.parse(localStorage.getItem(KEY) || '{}');
        for (var s in saved) { if (saved[s] != null) { cfg[s] = saved[s]; } }
    } catch (e) {}

    function persist() {
        try { localStorage.setItem(KEY, JSON.stringify(cfg)); } catch (e) {}
    }

    function push() {
        window.__MJ_CFG = cfg;
        try { if (window.__MJ_ENGINE) { window.__MJ_ENGINE.cfg = cfg; } } catch (e) {}
    }

    var CSS = [
        // 面板：固定宽 + 高度自适应（内容超出时 .bd 内部滚动，不再被屏幕底裁掉）
        '#mj_panel{position:fixed;left:auto;right:6px;top:96px;width:236px;max-width:calc(100vw - 12px);z-index:2147483000;',
        'display:flex;flex-direction:column;max-height:calc(100vh - 104px);',
        'font:12px/1.5 -apple-system,"PingFang SC",sans-serif;color:#e9edf5;',
        'background:linear-gradient(180deg,rgba(23,26,38,.96),rgba(17,19,29,.97));',
        'border:1px solid rgba(255,255,255,.12);border-radius:12px;box-shadow:0 10px 28px rgba(0,0,0,.45);',
        'backdrop-filter:blur(8px);overflow:hidden;}',
        '#mj_panel .hd{flex:0 0 auto;display:flex;align-items:center;justify-content:space-between;padding:8px 10px;',
        'background:rgba(255,255,255,.05);cursor:move;user-select:none;touch-action:none;}',
        '#mj_panel .hd b{font-size:12.5px;letter-spacing:.5px}',
        '#mj_panel .hd i{font-style:normal;color:#8d97ab;font-size:11px}',
        '#mj_panel .hd a{color:#9aa4b8;text-decoration:none;font-size:15px;padding:0 3px}',
        '#mj_panel .bd{flex:1 1 auto;overflow-y:auto;-webkit-overflow-scrolling:touch;padding:6px 10px 9px}',
        '#mj_panel .sec{margin:7px 0 3px;color:#7f8aa3;font-size:10.5px;letter-spacing:1px}',
        '#mj_panel .row{display:flex;align-items:center;justify-content:space-between;padding:3.5px 0;gap:6px}',
        '#mj_panel .row span{color:#ccd5e4;flex:1;min-width:0;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}',
        '#mj_panel .row b{color:#ffb056;font-weight:600;max-width:62%;text-align:right;',
        'overflow:hidden;text-overflow:ellipsis;white-space:nowrap}',
        '#mj_panel .sw{flex:0 0 34px;width:34px;height:18px;border-radius:9px;background:#39404f;position:relative;cursor:pointer;transition:.15s}',
        '#mj_panel .sw.on{background:#ff7a45}',
        '#mj_panel .sw:after{content:"";position:absolute;top:2px;left:2px;width:14px;height:14px;border-radius:50%;background:#fff;transition:.15s}',
        '#mj_panel .sw.on:after{left:18px}',
        '#mj_panel select{background:#2a3040;color:#e9edf5;border:1px solid #3b4356;border-radius:6px;font-size:11.5px;padding:1px 3px;max-width:84px}',
        '#mj_panel input{flex:0 0 46px;width:46px;background:#2a3040;color:#e9edf5;border:1px solid #3b4356;border-radius:6px;',
        'font-size:11.5px;padding:1px 3px;text-align:center;-moz-appearance:textfield}',
        '#mj_panel input::-webkit-outer-spin-button,#mj_panel input::-webkit-inner-spin-button{-webkit-appearance:none;margin:0}',
        '#mj_panel .btns{display:flex;gap:5px;margin-top:8px}',
        '#mj_panel .btns button{flex:1;padding:6px 0;border:0;border-radius:7px;font-size:11.5px;color:#fff;cursor:pointer;background:#3a4256}',
        '#mj_panel .btns button.p{background:linear-gradient(135deg,#ff7a45,#ff5c2b)}',
        '#mj_panel .btns button.g{background:linear-gradient(135deg,#2f9e6e,#1f7a55)}',
        '#mj_panel .btns button.y{background:linear-gradient(135deg,#7a6bd8,#5a4bc0)}',
        '#mj_panel .log{margin-top:7px;max-height:74px;overflow:auto;color:#7d879b;font-size:10.5px;line-height:1.45;',
        'border-top:1px dashed rgba(255,255,255,.1);padding-top:5px;white-space:pre-wrap}',
        // 胶囊：同样可拖，避免挡住游戏底部按钮
        '#mj_pill{position:fixed;left:auto;right:8px;top:150px;z-index:2147483000;padding:7px 10px;border-radius:16px;',
        'font:12px -apple-system,"PingFang SC",sans-serif;color:#fff;background:linear-gradient(135deg,#ff7a45,#ff5c2b);',
        'box-shadow:0 6px 18px rgba(255,92,43,.45);cursor:pointer;display:none;touch-action:none;user-select:none}'
    ].join('');

    function el(tag, cls, html) {
        var n = document.createElement(tag);
        if (cls) { n.className = cls; }
        if (html != null) { n.innerHTML = html; }
        return n;
    }

    var root = el('div');
    root.id = 'mj_panel';
    root.innerHTML =
        '<div class="hd"><div><b>麻友消消消</b> <i>v1.3</i></div><a href="javascript:void(0)" data-x="1">×</a></div>' +
        '<div class="bd">' +
        '<div class="sec">状态</div>' +
        '<div class="row"><span>引擎</span><b id="mj_phase">待机</b></div>' +
        '<div class="row"><span>关卡 / 剩余</span><b id="mj_lv">-</b></div>' +
        '<div class="row"><span>收集槽 / 棋盘</span><b id="mj_slot">-</b></div>' +
        '<div class="row"><span>道具 / 头像牌</span><b id="mj_sp">-</b></div>' +
        '<div class="row"><span>目标</span><b id="mj_goals">-</b></div>' +
        '<div class="sec">流程</div>' +
        '<div class="row"><span>自动消除（挂机核心）</span><div class="sw" data-k="autoMatch"></div></div>' +
        '<div class="row"><span>优先吃道具（时钟/闪电）</span><div class="sw" data-k="eatPickup"></div></div>' +
        '<div class="row"><span>优先消主播头像牌</span><div class="sw" data-k="pickWeekly"></div></div>' +
        '<div class="row"><span>自动点结算/领取</span><div class="sw" data-k="autoPopup"></div></div>' +
        '<div class="row"><span>自动下一关</span><div class="sw" data-k="autoNext"></div></div>' +
        '<div class="row"><span>无限复活（次数归零）</span><div class="sw" data-k="autoRevive"></div></div>' +
        '<div class="row"><span>开局自动清场</span><input id="mj_clearSec" type="number" min="1" max="180" step="1">' +
        '<div class="sw" data-k="autoClear"></div></div>' +
        '<div class="sec">数值</div>' +
        '<div class="row"><span>锁时间（倒计时不扣）</span><div class="sw" data-k="lockTime"></div></div>' +
        '<div class="row"><span>收集槽容量</span><select id="mj_slotSel">' +
        '<option value="7">7（原生）</option><option value="10">10</option><option value="12">12</option><option value="20">20</option></select></div>' +
        '<div class="row"><span>出牌间隔</span><select id="mj_intSel">' +
        '<option value="120">120ms 极速</option><option value="220">220ms 标准</option>' +
        '<option value="300">300ms 稳</option><option value="450">450ms 慢</option></select></div>' +
        '<div class="btns"><button class="y" id="mj_probe">探测</button>' +
        '<button class="g" id="mj_clear">一键清场</button>' +
        '<button class="p" id="mj_reset">关数值</button></div>' +
        '<div class="log" id="mj_log">面板已就绪</div>' +
        '</div>';

    var pill = el('div');
    pill.id = 'mj_pill';
    pill.textContent = '消消消设置';

    function ensureStyle() {
        if (document.getElementById('mj_style')) { return; }
        var st = el('style');
        st.id = 'mj_style';
        st.textContent = CSS;
        (document.head || document.documentElement).appendChild(st);
    }

    function mount() {
        ensureStyle();
        if (!document.body) { setTimeout(mount, 200); return; }
        if (!document.getElementById('mj_panel')) { document.body.appendChild(root); }
        if (!document.getElementById('mj_pill')) { document.body.appendChild(pill); }
    }

    /* ---------------- 拖动与位置记忆 ---------------- */
    var POS_PANEL = 'mj_pos_v1';
    var POS_PILL = 'mj_pos_pill_v1';
    var swallowTap = false;

    function clamp(v, lo, hi) { return v < lo ? lo : (v > hi ? hi : v); }

    function restorePos(key, node, defW, defRight, defTop) {
        var vw = window.innerWidth || 360, vh = window.innerHeight || 640;
        var w = node.offsetWidth || defW;
        var h = node.offsetHeight || 0;
        var pos = null;
        try { pos = JSON.parse(localStorage.getItem(key) || 'null'); } catch (e) {}
        var left, top;
        if (pos && typeof pos.left === 'number' && typeof pos.top === 'number') {
            left = pos.left; top = pos.top;                 // 上次拖到的位置
        } else {
            left = vw - w - defRight; top = defTop;         // 默认贴右侧
        }
        left = clamp(left, 0, Math.max(0, vw - w));
        top = clamp(top, 0, Math.max(0, vh - Math.min(h || 60, 60)));
        node.style.left = left + 'px';
        node.style.top = top + 'px';
        node.style.right = 'auto';
    }

    // 面板高度跟着「拖动后的 top」变，保证底边永远落在视口内，内容超出就内部滚动
    function fitHeight(node) {
        if (!node || node.id !== 'mj_panel') { return; }
        var vh = window.innerHeight || 640;
        var top = parseFloat(node.style.top) || 0;
        node.style.maxHeight = Math.max(180, vh - top - 8) + 'px';
    }

    function savePos(key, node) {
        try {
            localStorage.setItem(key, JSON.stringify({
                left: Math.round(parseFloat(node.style.left) || 0),
                top: Math.round(parseFloat(node.style.top) || 0)
            }));
        } catch (e) {}
    }

    // 面板拖标题栏、胶囊拖整块；位移超过 6px 才算拖动，拖完紧接的 click 会被吞掉（防误关/误展开）
    function makeDrag(node, handle, key) {
        var down = false, moved = false, sx = 0, sy = 0, ox = 0, oy = 0;
        handle.addEventListener('pointerdown', function (ev) {
            if (ev.target && ev.target.getAttribute && ev.target.getAttribute('data-x')) { return; }
            var r = node.getBoundingClientRect();
            down = true; moved = false;
            sx = ev.clientX; sy = ev.clientY; ox = r.left; oy = r.top;
            try { handle.setPointerCapture(ev.pointerId); } catch (e) {}
        }, true);

        handle.addEventListener('pointermove', function (ev) {
            if (!down) { return; }
            var dx = ev.clientX - sx, dy = ev.clientY - sy;
            if (!moved && (Math.abs(dx) + Math.abs(dy) > 6)) { moved = true; }
            if (!moved) { return; }
            var vw = window.innerWidth || 360, vh = window.innerHeight || 640;
            var w = node.offsetWidth || 60, h = node.offsetHeight || 40;
            node.style.left = clamp(ox + dx, 0, Math.max(0, vw - w)) + 'px';
            node.style.right = 'auto';
            node.style.top = clamp(oy + dy, 0, Math.max(0, vh - Math.min(h, 48))) + 'px';
            fitHeight(node);
        }, true);

        function end(ev) {
            if (!down) { return; }
            down = false;
            if (moved) {
                savePos(key, node);
                swallowTap = true;
                setTimeout(function () { swallowTap = false; }, 0);
                ev.stopPropagation();
            }
        }
        handle.addEventListener('pointerup', end, true);
        handle.addEventListener('pointercancel', end, true);
    }

    /* ---------------- 交互 ---------------- */
    function paint() {
        root.querySelectorAll('.sw').forEach(function (sw) {
            var k = sw.getAttribute('data-k');
            if (cfg[k]) { sw.classList.add('on'); } else { sw.classList.remove('on'); }
        });
        var ss = document.getElementById('mj_slotSel');
        if (ss) { ss.value = String(cfg.slot); }
        var is = document.getElementById('mj_intSel');
        if (is) { is.value = String(cfg.interval); }
        var cs = document.getElementById('mj_clearSec');
        if (cs) { cs.value = String(cfg.autoClearSec); }
    }

    root.addEventListener('click', function (ev) {
        if (swallowTap) { swallowTap = false; return; }
        var t = ev.target;
        if (t && t.getAttribute && t.getAttribute('data-x')) {
            root.style.display = 'none';
            pill.style.display = 'block';
            return;
        }
        if (t && t.classList && t.classList.contains('sw')) {
            var k = t.getAttribute('data-k');
            cfg[k] = !cfg[k];
            persist(); push(); paint(); refresh();
        }
    });

    document.addEventListener('change', function (ev) {
        var id = ev.target && ev.target.id;
        if (id === 'mj_slotSel') { cfg.slot = Number(ev.target.value) || 7; persist(); push(); }
        if (id === 'mj_intSel') { cfg.interval = Number(ev.target.value) || 220; persist(); push(); }
        if (id === 'mj_clearSec') {
            var v = Math.max(1, Math.min(180, Math.floor(Number(ev.target.value) || 10)));
            cfg.autoClearSec = v;
            ev.target.value = String(v);
            persist(); push();
        }
    });

    root.addEventListener('click', function (ev) {
        var id = ev.target && ev.target.id;
        if (!id) { return; }
        if (id === 'mj_probe') {
            try { window.__MJ_ENGINE && window.__MJ_ENGINE.probe(); } catch (e) {}
            refresh();
        } else if (id === 'mj_clear') {
            try {
                var r = window.__MJ_ENGINE && window.__MJ_ENGINE.clear();
                document.getElementById('mj_log').textContent = String(r || '无引擎');
            } catch (e) { document.getElementById('mj_log').textContent = '清场异常：' + e.message; }
        } else if (id === 'mj_reset') {
            cfg.lockTime = false; cfg.slot = 7; cfg.interval = 220; cfg.autoRevive = false;
            persist(); push(); paint();
            document.getElementById('mj_log').textContent = '数值已复位（锁时间关 / 槽 7 / 220ms）';
            refresh();
        }
    });

    pill.addEventListener('click', function () {
        if (swallowTap) { swallowTap = false; return; }
        pill.style.display = 'none';
        root.style.display = 'flex';
        fitHeight(root);
    });

    function refresh() {
        var stt = null;
        try { stt = window.__MJ_ENGINE && window.__MJ_ENGINE.status(); } catch (e) {}
        var q = function (id) { return document.getElementById(id); };
        if (!stt) {
            if (q('mj_phase')) { q('mj_phase').textContent = '引擎未注入'; }
            return;
        }
        if (q('mj_phase')) {
            q('mj_phase').textContent = (stt.phase || '-') + (stt.autoClearIn >= 0 ? ' · ' + stt.autoClearIn + 's' : '');
        }
        if (q('mj_lv')) { q('mj_lv').textContent = stt.hasSession ? ('第' + stt.level + '关 / ' + stt.remainingSec + 's') : '-'; }
        if (q('mj_slot')) { q('mj_slot').textContent = stt.hasSession ? (stt.slot + ' / ' + stt.board + '张') : '-'; }
        if (q('mj_sp')) { q('mj_sp').textContent = stt.hasSession ? (stt.special || '-') : '-'; }
        if (q('mj_goals')) { q('mj_goals').textContent = stt.goals || '-'; }
        if (q('mj_log')) {
            var lines = (stt.log || []).slice(-4);
            var msg = lines.length ? lines.join('\n') : (stt.msg || '等待游戏加载');
            if (q('mj_log').textContent !== msg) { q('mj_log').textContent = msg; }
        }
    }

    window.__MJ9_REFRESH = refresh;
    window.__MJ9_PANEL = { show: function () { mount(); root.style.display = 'flex'; fitHeight(root); pill.style.display = 'none'; } };
    window.__MJ = {
        cfg: cfg,
        cmd: function (c) {
            if (c === 'start') { cfg.autoMatch = true; cfg.autoPopup = true; }
            if (c === 'stop') { cfg.autoMatch = false; cfg.autoPopup = false; }
            persist(); push(); paint(); refresh();
            return 'ok';
        },
        clear: function () { return window.__MJ_ENGINE ? window.__MJ_ENGINE.clear() : 'no engine'; }
    };
    window.__MJ9_REPAINT = function () { paint(); refresh(); };

    mount();
    restorePos(POS_PANEL, root, 236, 6, 96);
    restorePos(POS_PILL, pill, 96, 8, 150);
    makeDrag(root, root.querySelector('.hd') || root, POS_PANEL);
    makeDrag(pill, pill, POS_PILL);
    fitHeight(root);
    window.addEventListener('resize', function () { fitHeight(root); });
    window.addEventListener('orientationchange', function () { setTimeout(function () { fitHeight(root); }, 300); });
    paint();
    push();
    refresh();
    setInterval(refresh, 700);
})();
