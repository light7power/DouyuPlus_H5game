/* ============================================================================
 * 麻友消消消 · 引擎数值层 v1.3
 * 目标页：https://chess-res-c.soomigame.com/mjrelease/  （Cocos Creator 3.8.8，斗鱼 H5）
 *
 * 一切结论都来自官方线上包 /mjrelease/assets/main/index.393bb.js 的静态逆向，不是猜字段：
 *   MatchSession  (chunks:///_virtual/MatchSession.ts)
 *     this.board[]        {tokenId, itemId, pickup?}
 *     this.collector      MatchCollector（this.capacity 默认 7，满即 collector_full 判负）
 *     this.goals          MatchGoal（targets/collected/complete）
 *     this.timer          MatchTimer（remainingMsValue / tick(ms) → expired）
 *     this.resultResolver.resultResolver.current()  → {outcome, reason}
 *     select(tokenId) / tick(ms) / removeBoardTokens(ids) / reviveCount
 *   MatchTimer
 *     tick(ms) 内部扣 remainingMsValue；返回 true = 时间到
 *   Match3DController（ccclass 'Match3DController'，挂在 GameplayPage 场景节点）
 *     this.session      正在进行的 MatchSession
 *     this.tokenNodes   tokenId → 3D 节点（commitSelection 第二参要它）
 *     canPick() / commitSelection(tokenId, node) / renderStatus() / routeResult(result)
 *
 * ── 三类牌（v1.1 起按官方 model 表区分，全部有源码依据） ──────────────
 *   modelTypes = Map(itemId → 类型字符串)，MatchSession 构造时从 model 表灌入：
 *     "clock"          时钟牌  → select() 走 applyPickup() → timer.add(10) 加 10 秒
 *     "lightningBolt"  闪电牌  → select() 走 applyPickup() → removeCompleteTriples(1,true) 消一组
 *     "weekly"         主播头像牌（贴图 cardItems/streamers/）→ select() 走 isWeekly 分支，
 *                      单张即消耗、不进收集槽、记 weeklyClearCount
 *   道具牌另有 pickup 标记（tokenId 形如 "关卡:pickup:类型:序号"），通行证钥匙 pickup==="key"。
 *   ⚠ removeBoardTokens() 内部 `if (token.pickup) return 0`，**跳过 pickup** ——
 *     所以想清掉道具牌必须走 select()，不能指望批量移除接口。
 *
 * 因此本层接管的是「官方自己的方法」，不是 DOM 点击：
 *   自动消除   优先级：道具牌 → 主播头像牌(weekly) → 普通三消（按 itemId 同组 ≥3 张）
 *   锁时间     实例上包一层 timer.tick() 直接 return false（remainingMsValue 不再递减）
 *   收集槽扩容 collector.capacity 直接改（7 → 12/20，防 collector_full）
 *   一键清场   先 select() 吃掉全部道具牌与主播头像牌（走官方 applyPickup / isWeekly），
 *              再 removeBoardTokens(剩余普通牌) → 官方记目标 → goals_complete
 *   无限复活   result 判负时把 reviveCount 归零，绕开 maxRevives
 *
 * 默认除「自动消除 / 吃道具 / 优先头像」外全部关闭，值全部由页面面板（localStorage mj_cfg_v1）下发。
 * ========================================================================== */
(function () {
    'use strict';
    if (window.__MJ_ENGINE) { try { window.__MJ_ENGINE.resume && window.__MJ_ENGINE.resume(); } catch (e) {} return; }

    var DEFAULT = {
        engineOn: true,
        autoMatch: true,     // 流程：自动消除（挂机核心）
        autoPopup: true,     // 流程：自动点结算/领取/继续
        autoRevive: false,   // 流程：无限复活
        eatPickup: true,     // 流程：优先吃掉时钟/闪电等道具牌（不点就白躺在盘上）
        pickWeekly: true,    // 流程：优先消主播头像牌（weekly，单张即消并记周任务）
        autoNext: false,     // 流程：通关后自动点结算页的「下一关 / 继续」
        autoClear: false,    // 流程：开局 N 秒后自动一键清场
        autoClearSec: 10,    // 流程：上面的 N
        lockTime: false,     // 数值：锁时间
        slot: 7,             // 数值：收集槽容量
        interval: 220        // 数值：出牌间隔 ms
    };

    // 与面板共用同一个对象：面板直接改字段，引擎 200ms 轮询即可读到，不需要互相拷贝
    var CFG = window.__MJ_CFG = window.__MJ_CFG || {};
    for (var k in DEFAULT) { if (CFG[k] == null) { CFG[k] = DEFAULT[k]; } }

    var st = {
        cc: null,
        ctl: null,
        session: null,
        timerHooked: null,   // 已被接管的 timer 实例
        slotApplied: -1,
        lastPick: 0,
        lastPopup: 0,
        lastRevive: 0,
        lastNext: 0,
        levelStartAt: 0,     // 当前 session 开工时刻（开局自动清场计时用）
        autoClearedFor: null,// 已自动清过场的 session 对象
        picks: 0,
        clears: 0,
        clicks: 0,
        phase: '待机',
        msg: '等待游戏加载',
        log: []
    };

    function log(msg) {
        st.msg = msg;
        st.log.push(new Date().toTimeString().slice(0, 8) + ' ' + msg);
        if (st.log.length > 8) { st.log.shift(); }
        try { if (window.__MJ9_REFRESH) { window.__MJ9_REFRESH(); } } catch (e) {}
    }

    /* ---------------- 找 cc 引擎 ---------------- */
    function getCC() {
        if (st.cc && st.cc.director) { return st.cc; }
        if (window.cc && window.cc.director) { st.cc = window.cc; return st.cc; }
        if (!st.ccLoading && window.System && typeof window.System.import === 'function') {
            st.ccLoading = true;
            try {
                window.System.import('cc').then(function (m) {
                    if (m && m.director) { st.cc = m; log('cc 引擎已获取（System.import）'); }
                })['catch'](function () { st.ccLoading = false; });
            } catch (e) { st.ccLoading = false; }
        }
        return null;
    }

    /* ---------------- 找 Match3DController 组件 ---------------- */
    function isController(cp) {
        if (!cp || !cp.constructor) { return false; }
        var n = cp.constructor.name || '';
        if (n === 'Match3DController') { return true; }
        // 混淆兜底：按官方方法鸭子判别
        return !!(cp.tokenNodes && typeof cp.commitSelection === 'function' && typeof cp.renderStatus === 'function');
    }

    function findController() {
        var cc = getCC();
        if (!cc || !cc.director) { return null; }
        var scene = null;
        try { scene = cc.director.getScene(); } catch (e) {}
        if (!scene) { return null; }
        var found = null;
        var walk = function (n) {
            if (found || !n || n.isValid === false) { return; }
            var comps = n.components || n._components || [];
            for (var i = 0; i < comps.length; i++) {
                if (isController(comps[i])) { found = comps[i]; return; }
            }
            var ch = n.children || [];
            for (var j = 0; j < ch.length; j++) { walk(ch[j]); }
        };
        walk(scene);
        return found;
    }

    /* ---------------- 时间锁 ---------------- */
    function hookTimer(session) {
        if (!session || !session.timer || st.timerHooked === session.timer) { return; }
        var t = session.timer;
        var orig = t.tick;
        if (typeof orig !== 'function') { return; }
        t.tick = function (ms) {
            if (CFG.engineOn && CFG.lockTime) {
                // 不扣时间，HUD 读 remainingMs（getter）→ 秒数原地停住
                return false;
            }
            return orig.call(t, ms);
        };
        st.timerHooked = t;
        log('已接管 MatchTimer.tick（锁时间 ' + (CFG.lockTime ? '开' : '关') + '）');
    }

    /* ---------------- 收集槽 ---------------- */
    function applySlot(session) {
        if (!session || !session.collector) { return; }
        var want = Math.max(3, Math.min(30, Number(CFG.slot) || 7));
        if (st.slotApplied === want && session.collector.capacity === want) { return; }
        session.collector.capacity = want;
        st.slotApplied = want;
        log('收集槽容量 → ' + want);
    }

    /* ---------------- 特殊牌判定（model 表） ---------------- */
    function modelTypeOf(s, itemId) {
        try {
            var mt = s && s.modelTypes;
            if (!mt || typeof mt.get !== 'function') { return ''; }
            return mt.get(Math.floor(Number(itemId))) || '';
        } catch (e) { return ''; }
    }

    function isWeeklyTile(s, t) {
        if (!t) { return false; }
        try { if (typeof s.isWeekly === 'function') { return !!s.isWeekly(t.itemId); } } catch (e) {}
        return modelTypeOf(s, t.itemId) === 'weekly';
    }

    // 把棋盘拆成「道具牌 / 主播头像牌 / 普通牌」三堆，供优先级与清场共用
    function classify(s, board) {
        var out = { pickup: [], weekly: [], plain: [] };
        for (var i = 0; i < board.length; i++) {
            var t = board[i];
            if (!t) { continue; }
            if (t.pickup) { out.pickup.push(t); }
            else if (isWeeklyTile(s, t)) { out.weekly.push(t); }
            else { out.plain.push(t); }
        }
        return out;
    }

    /* ---------------- 自动消除 ---------------- */
    function pickToken(tid) {
        var ctl = st.ctl;
        if (!ctl) { return false; }
        var node = (ctl.tokenNodes || {})[tid];
        if (!node) { return false; }
        try {
            ctl.commitSelection(tid, node);
            st.picks++;
            st.lastPick = Date.now();
            return true;
        } catch (e) {
            log('选牌失败：' + (e && e.message));
            return false;
        }
    }

    function autoStep() {
        if (!CFG.engineOn || !CFG.autoMatch) { return; }
        var ctl = st.ctl, s = st.session;
        if (!ctl || !s) { return; }
        if (typeof ctl.canPick === 'function' && !ctl.canPick()) { return; }
        var snap;
        try { snap = s.snapshot(); } catch (e) { return; }
        if (!snap || snap.result) { return; }
        var now = Date.now();
        var gap = Math.max(80, Math.min(1500, Number(CFG.interval) || 220));
        if (now - st.lastPick < gap) { return; }

        var one = classify(s, snap.board || []);
        st.pickups = one.pickup.length;
        st.weeklys = one.weekly.length;

        // 一级：道具牌。点它就走官方 applyPickup —— 时钟 +10 秒、闪电自动消一组、未知类型只移除自身。
        // 不点的话它们会一直躺在盘上，等于道具全废（v1 的最大问题）。
        if (CFG.eatPickup) {
            for (var a = 0; a < one.pickup.length; a++) {
                if (pickToken(one.pickup[a].tokenId)) { st.phase = '吃道具'; return; }
            }
        }

        // 二级：主播头像牌（weekly）。官方 select 走 isWeekly 分支：单张即消耗、不进收集槽、记周任务，
        // 所以它根本不该等凑够三张 —— v1 当普通牌处理，导致头像牌常常凑不齐就一直不动。
        if (CFG.pickWeekly) {
            for (var b = 0; b < one.weekly.length; b++) {
                if (pickToken(one.weekly[b].tokenId)) { st.phase = '消头像'; return; }
            }
        }

        // 三级：普通三消。按 itemId 找同组，能补齐的分组才出手。
        var inCollector = {};
        (snap.collector || []).forEach(function (c) { inCollector[c.itemId] = (inCollector[c.itemId] || 0) + 1; });
        var counts = {}, toks = {};
        one.plain.forEach(function (t) {
            counts[t.itemId] = (counts[t.itemId] || 0) + 1;
            (toks[t.itemId] = toks[t.itemId] || []).push(t.tokenId);
        });
        // 能否凑成三张 = 收集槽里已有的同名牌 + 棋盘上剩下的同名牌。
        // 只认「还能补齐」的分组，否则会把棋盘拆散成 2+2+2、永远消不掉。
        var bestId = null, bestScore = -1;
        for (var id in counts) {
            var inc = inCollector[id] || 0;
            if (inc + counts[id] < 3) { continue; }
            var score = inc * 100 + counts[id];
            if (score > bestScore) { bestScore = score; bestId = id; }
        }
        if (bestId == null) { return; }
        if (pickToken(toks[bestId][0])) { st.phase = '自动消除中'; }
    }

    /* ---------------- 一键清场（含道具牌与主播头像牌） ---------------- */
    function clearBoard(session) {
        var ctl = findController() || st.ctl;
        var s = session || (ctl && ctl.session) || st.session;
        if (!s) { return '没有正在进行的关卡'; }
        var snap;
        try { snap = s.snapshot(); } catch (e) { return '读状态失败：' + (e && e.message); }
        if (!snap) { return '读状态失败'; }
        if (snap.result) { return '本关已结束：' + snap.result.outcome; }

        var one = classify(s, snap.board || []);
        var eaten = 0, weekly = 0, removed = [];

        function ended() {
            try { return !!(s.snapshot() && s.snapshot().result); } catch (e) { return true; }
        }

        // 1) 道具牌（时钟/闪电/钥匙）：removeBoardTokens 内部 `if (token.pickup) return 0` 会跳过它们，
        //    必须逐个走 select() → applyPickup()，时钟才真的 +10 秒、闪电才真的消一组。
        for (var a = 0; a < one.pickup.length; a++) {
            if (ended()) { break; }
            try {
                var rr = s.select(one.pickup[a].tokenId);
                if (rr && rr.accepted) { eaten++; }
            } catch (e) { log('吃道具失败：' + (e && e.message)); }
        }

        // 2) 主播头像牌（weekly）：select() 走 isWeekly 分支，单张即消耗并记 weeklyClearCount
        for (var b = 0; b < one.weekly.length; b++) {
            if (ended()) { break; }
            try {
                var rw = s.select(one.weekly[b].tokenId);
                if (rw && rw.accepted) { weekly++; }
            } catch (e) { log('消头像失败：' + (e && e.message)); }
        }

        // 3) 剩余普通牌走官方批量移除（内部按 3*floor(n/3) 记 goals.recordMatch 与 noteWeeklyClears）
        var plainIds = one.plain.map(function (t) { return t.tokenId; });
        if (plainIds.length) {
            try { removed = s.removeBoardTokens(plainIds) || []; } catch (e) { log('批量移除失败：' + (e && e.message)); }
        }
        try { if (ctl.recycleAllTiles) { ctl.recycleAllTiles(); } } catch (e) {}
        try { ctl.renderStatus && ctl.renderStatus(); } catch (e) {}

        // 4) 棋盘上剩下的零散牌凑不成 3 张，这里对未完成的目标按「剩余数量」补记一次官方 recordMatch，
        //    然后走官方 finish('goals_complete')，结算弹窗、奖励、上报全部走游戏自己的链路。
        try {
            var goals = s.goals.progress();
            for (var gi = 0; gi < goals.length; gi++) {
                if (goals[gi].remaining > 0) { s.goals.recordMatch(goals[gi].id, goals[gi].remaining); }
            }
            if (s.goals.complete && !s.resultResolver.settled) { s.finish('goals_complete'); }
        } catch (e) { log('补记目标失败：' + (e && e.message)); }
        try { ctl.renderStatus && ctl.renderStatus(); } catch (e) {}
        try { var after = s.snapshot(); if (after && after.result) { ctl.routeResult && ctl.routeResult(after.result); } } catch (e) {}

        st.clears++;
        var txt = '清场：道具 ' + eaten + ' / 头像 ' + weekly + ' / 普通 ' + removed.length + ' 张';
        log(txt);
        return txt;
    }

    /* ---------------- 自动点弹窗（只认白名单文案） ---------------- */
    var WORDS = ['领取奖励', '领取', '继续挑战', '继续', '下一关', '确定', '好的', '知道了'];

    function labelOf(node) {
        var cc = st.cc;
        var L = cc && cc.Label;
        if (L && node.getComponent) {
            var lb = node.getComponent(L);
            if (lb && typeof lb.string === 'string') { return lb.string; }
        }
        var comps = node.components || node._components || [];
        for (var i = 0; i < comps.length; i++) {
            var c = comps[i];
            if (c && typeof c.string === 'string') { return c.string; }
        }
        return '';
    }

    /* ---------------- 节点 / 按钮工具 ---------------- */
    // 真机日志（1.0.16 面板「探测」）显示：PopView 下 cc.Button 只扫出「close」，
    // 而场景里确实存在“下一关”文案 —— 说明主按钮要么是 Button 子类、要么文案挂在不带 Button
    // 的 Label 子节点上。所以统一改成「从文案节点往上找真正的按钮再触发」，不再只按节点名猜。
    function compsOf(n) { return (n && (n.components || n._components)) || []; }

    function buttonCompOf(n) {
        var cs = compsOf(n);
        for (var i = 0; i < cs.length; i++) {
            var c = cs[i];
            if (!c) { continue; }
            var cn = c.constructor ? (c.constructor.name || '') : '';
            if (cn === 'Button' || (c.clickEvents && c.clickEvents.length)) { return c; }
        }
        return null;
    }

    function findButtonUp(n, maxUp) {
        var up = maxUp || 8, cur = n;
        while (cur && up-- > 0) {
            var b = buttonCompOf(cur);
            if (b) { return { node: cur, comp: b }; }
            cur = cur.parent;
        }
        return null;
    }

    function fireButton(node, comp) {
        var fired = false;
        var ce = comp && comp.clickEvents;
        if (ce && ce.length) {
            for (var i = 0; i < ce.length; i++) {
                try { ce[i].emit([ce[i].customEventData]); fired = true; } catch (e) {}
            }
        }
        if (!fired) {
            // 没有 clickEvents 的按钮靠 touch 事件驱动，挨个试一遍
            var evs = ['click', 'touchend', 'touch-end', 'mouseup'];
            for (var j = 0; j < evs.length; j++) {
                try { node.emit(evs[j], node); fired = true; } catch (e) {}
            }
        }
        return fired;
    }

    function clickNode(node) {
        if (!node) { return false; }
        var hit = findButtonUp(node, 8);
        if (hit) { return fireButton(hit.node, hit.comp); }
        return fireButton(node, null);
    }

    function pathOf(n) {
        var p = [], cur = n, i = 0;
        while (cur && i++ < 8) { p.unshift(cur.name || '?'); cur = cur.parent; }
        return p.join('/');
    }

    // 扫一棵子树：所有带按钮组件的节点 + 所有带文字文案的节点（诊断与定位共用）
    function scanNodes(root, maxDepth) {
        var out = { buttons: [], labels: [] };
        var walk = function (n, d) {
            if (!n || n.isValid === false || d > maxDepth) { return; }
            if (n.activeInHierarchy === false) { return; }
            var b = buttonCompOf(n);
            var lb = labelOf(n) || '';
            if (b) { out.buttons.push({ node: n, name: n.name || '?', label: lb, comp: b }); }
            if (lb) { out.labels.push({ node: n, text: lb, path: pathOf(n) }); }
            var ch = n.children || [];
            for (var i = 0; i < ch.length; i++) { walk(ch[i], d + 1); }
        };
        walk(root, 0);
        return out;
    }

    function autoPopup() {
        if (!CFG.engineOn || !CFG.autoPopup) { return; }
        var now = Date.now();
        if (now - st.lastPopup < 800) { return; }
        var s = st.session;
        var settled = false;
        try { settled = !!(s && s.snapshot().result); } catch (e) {}
        if (!settled) { return; }
        var cc = getCC();
        if (!cc) { return; }
        var scene = null;
        try { scene = cc.director.getScene(); } catch (e) {}
        if (!scene) { return; }
        var hit = null;
        var walk = function (n) {
            if (hit || !n || n.isValid === false || n.activeInHierarchy === false) { return; }
            var txt = (labelOf(n) || '').replace(/\s+/g, '');
            if (txt) {
                for (var i = 0; i < WORDS.length; i++) {
                    if (txt === WORDS[i] || txt.indexOf(WORDS[i]) >= 0) { hit = n; return; }
                }
            }
            var ch = n.children || [];
            for (var j = 0; j < ch.length; j++) { walk(ch[j]); }
        };
        walk(scene);
        if (hit && clickNode(hit)) {
            st.lastPopup = now;
            st.clicks++;
            log('点弹窗：' + labelOf(hit));
        }
    }

    /* ---------------- 无限复活 ---------------- */
    function autoRevive() {
        if (!CFG.engineOn || !CFG.autoRevive) { return; }
        var s = st.session;
        if (!s) { return; }
        var now = Date.now();
        if (now - st.lastRevive < 1000) { return; }
        st.lastRevive = now;
        var r = null;
        try { r = s.snapshot().result; } catch (e) {}
        if (r && r.outcome === 'failed') {
            s.reviveCount = 0;   // 让 canRevive() 始终为真
            st.phase = '可复活（次数已重置）';
        }
    }

    /* ---------------- 结算页按钮：自动下一关 ---------------- */
    // 结算 UI 挂在控制器 options.uiNode 的 PopView 下（同 resultPopupOpened 的判定路径），
    // 节点名 WinPopLevelPass / WinPopLoseByTimer / WinPopCollectorFull，按钮是 cc.Button。
    function popViewNode() {
        var ctl = st.ctl || findController();
        var ui = ctl && ctl.options && ctl.options.uiNode;
        if (!ui) { return null; }
        try {
            if (ui.getChildByName) { return ui.getChildByName('PopView') || ui; }
        } catch (e) {}
        return ui;
    }

    function buttonsUnder(root) {
        var out = [];
        if (!root) { return out; }
        var walk = function (n) {
            if (!n || n.isValid === false || n.activeInHierarchy === false) { return; }
            var comps = n.components || n._components || [];
            for (var i = 0; i < comps.length; i++) {
                var c = comps[i];
                var cn = c && c.constructor ? (c.constructor.name || '') : '';
                if (cn === 'Button' || (c && c.clickEvents)) { out.push(n); break; }
            }
            var ch = n.children || [];
            for (var j = 0; j < ch.length; j++) { walk(ch[j]); }
        };
        walk(root);
        return out;
    }

    // 主按钮白名单 / 黑名单：黑名单优先，宁可停在结算页也不点广告、复活、返回首页
    var NEXT_WORDS = /下一关|下关|继续挑战|继续|再来一局|next|continue|primary|confirm|ok|确定/i;
    var BAD_WORDS = /close|return_home|home|back|exit|ad\b|广告|revive|复活|double|双倍|watch|领取|领奖/i;

    function autoNext() {
        if (!CFG.engineOn || !CFG.autoNext) { return; }
        var s = st.session;
        if (!s) { return; }
        var r = null;
        try { r = s.snapshot().result; } catch (e) { return; }
        if (!r || r.outcome !== 'success') { return; }
        var now = Date.now();
        if (now - st.lastNext < 2000) { return; }
        var pop = popViewNode();
        if (!pop) { return; }
        var scan = scanNodes(pop, 6);
        var pick = null, why = '';
        // 1) 按钮自身的节点名或按钮内文案命中
        for (var i = 0; i < scan.buttons.length; i++) {
            var b = scan.buttons[i], nm = String(b.name || ''), lb = String(b.label || '');
            if (BAD_WORDS.test(nm) || BAD_WORDS.test(lb)) { continue; }
            if (NEXT_WORDS.test(nm) || NEXT_WORDS.test(lb)) {
                pick = b.node;
                why = '按钮「' + nm + '」' + (lb ? '“' + lb + '”' : '');
                break;
            }
        }
        // 2) 文案挂在 Label 子节点上：从文案节点往上找真正的按钮
        if (!pick) {
            for (var j = 0; j < scan.labels.length; j++) {
                var L = scan.labels[j];
                if (BAD_WORDS.test(L.text) || !NEXT_WORDS.test(L.text)) { continue; }
                var hit = findButtonUp(L.node, 8);
                if (hit) {
                    pick = hit.node;
                    why = '文案“' + L.text + '”→ 按钮「' + (hit.node.name || '?') + '」（' + pathOf(hit.node) + '）';
                } else {
                    pick = L.node;
                    why = '文案“' + L.text + '”（' + L.path + '，无按钮组件，直接派发事件）';
                }
                break;
            }
        }
        // 3) 兜底：整个场景里找“下一关”文案（真机上 PopView 可能重挂到别的 UI 根，
        //    1.0.16 的探测日志就只扫到 close）
        if (!pick) {
            var scene = null;
            try { var cc0 = getCC(); scene = cc0 && cc0.director && cc0.director.getScene(); } catch (e) {}
            if (scene) {
                var all = scanNodes(scene, 8);
                for (var m = 0; m < all.labels.length; m++) {
                    var L2 = all.labels[m];
                    if (BAD_WORDS.test(L2.text) || !NEXT_WORDS.test(L2.text)) { continue; }
                    var hit2 = findButtonUp(L2.node, 10);
                    pick = hit2 ? hit2.node : L2.node;
                    why = '全场景文案“' + L2.text + '”→ ' + pathOf(pick);
                    break;
                }
            }
        }
        if (!pick) {
            st.phase = '结算页 ' + scan.buttons.length + ' 个按钮，未识别主按钮';
            return;
        }
        if (clickNode(pick)) {
            st.lastNext = now;
            st.clicks++;
            log('自动下一关：' + why);
        }
    }

    /* ---------------- 开局 N 秒自动清场 ---------------- */
    function autoClearTick(s, snap) {
        if (!CFG.engineOn || !CFG.autoClear || !s || !snap) { return; }
        var sec = Math.max(1, Math.min(180, Math.floor(Number(CFG.autoClearSec) || 0)));
        if (!sec || !st.levelStartAt) { return; }
        if (snap.result) { return; }
        if (st.autoClearedFor === s) { return; }
        if (Date.now() - st.levelStartAt < sec * 1000) { return; }
        st.autoClearedFor = s;
        var r = clearBoard(s);
        log('开局 ' + sec + 's 自动清场：' + r);
    }

    /* ---------------- 主循环 ---------------- */
    function tickLoop() {
        try {
            var ctl = findController();
            if (!ctl) {
                st.phase = '待机';
                if (st.session) { st.session = null; st.ctl = null; st.timerHooked = null; }
                return;
            }
            st.ctl = ctl;
            if (ctl.session !== st.session) {
                st.session = ctl.session || null;
                st.slotApplied = -1;
                st.timerHooked = null;
                st.levelStartAt = st.session ? Date.now() : 0;
                st.autoClearedFor = null;
                if (st.session) { log('发现关卡 session（第 ' + (st.session.level && st.session.level.levelId) + ' 关）'); }
            }
            var s = st.session;
            if (!s) { st.phase = '待机'; return; }
            hookTimer(s);
            applySlot(s);
            var snap = s.snapshot();
            if (snap.result) {
                st.phase = snap.result.outcome === 'success' ? '已通关' : '失败：' + snap.result.reason;
            } else if (CFG.autoMatch) {
                st.phase = '挂机中';
            } else {
                st.phase = '手动';
            }
            autoStep();
            autoPopup();
            autoRevive();
            autoClearTick(s, snap);
            autoNext();
        } catch (e) {
            st.msg = '引擎异常：' + (e && e.message);
        }
    }

    var loop = setInterval(tickLoop, 200);

    /* ---------------- 对外接口 ---------------- */
    function status() {
        var s = st.session, snap = null;
        try { snap = s ? s.snapshot() : null; } catch (e) {}
        return {
            phase: st.phase,
            msg: st.msg,
            level: snap ? snap.levelId : 0,
            remainingSec: snap ? Math.ceil(snap.remainingMs / 1000) : 0,
            slot: snap ? snap.collector.length + '/' + (s.collector.capacity || 7) : '-',
            board: snap ? snap.board.length : 0,
            special: (snap && s) ? (function () {
                var one = classify(s, snap.board || []);
                return '道具' + one.pickup.length + ' 头像' + one.weekly.length;
            })() : '-',
            goals: snap ? snap.goals.map(function (g) { return g.id + ':' + g.collected + '/' + g.count; }).join(' ') : '',
            picks: st.picks,
            clears: st.clears,
            clicks: st.clicks,
            autoClearIn: (CFG.autoClear && st.levelStartAt && !(snap && snap.result))
                ? Math.max(0, Math.floor(Number(CFG.autoClearSec) || 0) - Math.floor((Date.now() - st.levelStartAt) / 1000))
                : -1,
            hasController: !!st.ctl,
            hasSession: !!s,
            log: st.log.slice(-6)
        };
    }

    function probe() {
        var ctl = findController();
        if (!ctl) { log('未找到 Match3DController（请先点「开启挑战」进入关卡）'); return status(); }
        st.ctl = ctl;
        st.session = ctl.session || null;
        if (!st.session) { log('找到控制器但 session 为空（还在发牌）'); return status(); }
        if (!window.cc) { try { window.cc = st.cc; } catch (e) {} }
        var types = [];
        try {
            var mt = st.session.modelTypes;
            if (mt && typeof mt.forEach === 'function') {
                mt.forEach(function (v, k) { if (types.length < 8) { types.push(k + '=' + v); } });
            }
        } catch (e) {}
        var one = classify(st.session, st.session.board || []);
        log('探测成功：level=' + (st.session.level && st.session.level.levelId) +
            ' cap=' + st.session.collector.capacity + ' board=' + st.session.board.length +
            ' 道具' + one.pickup.length + ' 头像' + one.weekly.length +
            ' types=' + (types.length ? types.join(' ') : '空'));
        log('道具牌：' + one.pickup.slice(0, 4).map(function (t) {
            return t.itemId + '=' + (modelTypeOf(st.session, t.itemId) || '?') + '(' + (t.pickup || '-') + ')';
        }).join(' ') + (one.pickup.length ? '' : ' 无') +
            ' / 头像牌 itemId：' + (one.weekly.slice(0, 4).map(function (t) { return t.itemId; }).join(' ') || '无'));
        var pop = popViewNode();
        if (pop) {
            var kids = (pop.children || []).map(function (n) {
                return (n.name || '?') + (n.activeInHierarchy === false ? '(off)' : '');
            });
            log('PopView 子节点：' + (kids.length ? kids.join(' ') : '空'));
            var scan = scanNodes(pop, 6);
            log('可点节点 ' + scan.buttons.length + '：' + (scan.buttons.slice(0, 8).map(function (b) {
                return '「' + b.name + '」' + (b.label ? '“' + b.label + '”' : '');
            }).join(' ') || '无'));
            var anchors = scan.labels.filter(function (l) { return NEXT_WORDS.test(l.text); }).slice(0, 5);
            log('文案锚点：' + (anchors.length
                ? anchors.map(function (a) { return '“' + a.text + '”@' + a.path; }).join(' ')
                : '无“下一关/继续”文案'));
        } else {
            log('结算页 PopView 未找到（还没进结算页）');
        }
        return status();
    }

    function resume() {
        if (!loop) { loop = setInterval(tickLoop, 200); }
    }

    window.__MJ_ENGINE = {
        cfg: CFG,
        status: status,
        probe: probe,
        step: autoStep,      // 单步（面板/调试用，也用于 node 侧逻辑验证）
        clear: clearBoard,
        next: autoNext,
        resume: resume,
        log: log,
        _st: st
    };

    /* 面板每 500ms 拉一次状态；引擎自己也会在关键节点回调 __MJ9_REFRESH */
    log('引擎已加载，等待游戏场景（轮询 200ms）');
})();
