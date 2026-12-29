/*
 * 保卫鱼娘 · 页面内挂机助手（DouyuPlus 模块内置版）
 * 移植自 qlingzzmm01/douyu-guard-fish（Python + Playwright 桌面端，Apache 风格脚本逻辑）
 *
 * 与原版差异：
 *   - 原版用 Python 驱动浏览器、靠 CDP 鼠标轨迹点击，编排在 Python 里；
 *     这里把编排搬到页面内，直接 DOM click()，不再需要鼠标模拟；
 *   - 不包含「血条回满」「秒杀」这类要挖 React fiber 改引擎数值的部分
 *     （风险最高的一段，且和 WebView 环境强耦合），只做纯流程挂机；
 *   - 页面状态沿用原项目 JS_HOOK 的思路：hook fetch/XHR 抓 /actgame/ 响应，写 window.__WM9；
 *   - 配置由模块设置面板写入 window.__GF_CFG，本脚本启动时合并；
 *   - 一切付费动作（绝技、加速、刷新）只做哨兵，绝不点击。
 */
(function () {
  'use strict';
  if (window.__GF9_ACTIVE__) return;
  window.__GF9_ACTIVE__ = true;

  // ==================== 1. 配置 ====================
  var CFG = {
    autoRun: false,          // 自动开跑（面板可改）
    skillMode: 'random',     // random=一键随机 | score=按评分挑卡 | off=不自动选
    autoClaim: true,         // 自动领宝箱
    coinPlay: false,         // 免费用尽后是否用银币续打
    // 引擎数值层（面板「数值」区可改，即时同步给 guardfish_engine.js）
    dmgPct: 100,             // 伤害倍率 100-2000
    atkPct: 100,             // 我方攻速 100-1000
    enemySpdPct: 100,        // 怪物移速 0-100
    lockHp: false,           // 锁血
    oneHit: false,           // 秒杀
    tickMs: 900,
    challengeRetryMs: 15000,
    maxChallengeRetries: 6,
    finalClickCooldownMs: 3000,
    stopOnPayDialog: true    // 出现付费弹窗（加速/绝技）时停手
  };
  var CFG_KEY = 'gf9_cfg_v2';
  function mergeCfg(src) {
    if (!src || typeof src !== 'object') return;
    for (var k in src) {
      if (Object.prototype.hasOwnProperty.call(src, k) && src[k] !== undefined) CFG[k] = src[k];
    }
  }
  // 顺序：脚本默认 ← 模块注入（只带注入许可）← 页面面板保存过的设置
  try { mergeCfg(window.__GF_CFG); } catch (e) {}
  try {
    var savedRaw = localStorage.getItem(CFG_KEY);
    if (savedRaw) mergeCfg(JSON.parse(savedRaw));
  } catch (e) {}
  CFG.lockHp = !!CFG.lockHp;
  CFG.oneHit = !!CFG.oneHit;
  CFG.autoRun = !!CFG.autoRun;
  CFG.autoClaim = !!CFG.autoClaim;
  CFG.coinPlay = !!CFG.coinPlay;

  function persistCfg() {
    try {
      localStorage.setItem(CFG_KEY, JSON.stringify({
        autoRun: CFG.autoRun, skillMode: CFG.skillMode, autoClaim: CFG.autoClaim, coinPlay: CFG.coinPlay,
        dmgPct: CFG.dmgPct, atkPct: CFG.atkPct, enemySpdPct: CFG.enemySpdPct,
        lockHp: CFG.lockHp, oneHit: CFG.oneHit
      }));
    } catch (e) {}
  }
  // 引擎每 1s 读一次 window.__GF_CFG，这里把面板值写回去即热生效
  function pushEngineCfg() {
    try {
      var g = window.__GF_CFG || (window.__GF_CFG = {});
      if (g.engineOn === undefined) g.engineOn = true;
      g.dmgPct = CFG.dmgPct;
      g.atkPct = CFG.atkPct;
      g.enemySpdPct = CFG.enemySpdPct;
      g.lockHp = !!CFG.lockHp;
      g.oneHit = !!CFG.oneHit;
    } catch (e) {}
  }
  pushEngineCfg();

  var S = {
    running: false,
    rounds: 0,
    skills: 0,
    claims: 0,
    stopReason: '',
    logs: [],
    lastTick: 0,
    lastChallengeAt: 0,
    challengeTries: 0,
    lastFinalClickAt: 0,
    lastSkillAt: 0,
    lastClaimAt: 0,
    lastResultAt: 0,
    rejectUntil: 0,
    lastReadyLog: 0,
    resultHold: false
  };

  // ==================== 2. 网络状态（hook fetch / XHR） ====================
  var W = window.__WM9 = window.__WM9 || {
    panelInfo: null, battleInfo: null, stage: null, maxStage: 0,
    freeNum: null, battleSkill: null, battleOver: false,
    last: null, respCount: 0, rejectCode: 0, rejectAt: 0
  };

  function pick(url, j) {
    try {
      var d = (j && j.data) || {};
      W.last = { url: url, t: Date.now(), body: j };
      W.respCount++;
      if (url.indexOf('basics/panelInfo') >= 0) {
        W.panelInfo = j;
        if (d.userInfo && d.userInfo.freeNum != null) W.freeNum = d.userInfo.freeNum;
      }
      if (url.indexOf('game/battleInfo') >= 0) W.battleInfo = j;
      if (d.userInfo && d.userInfo.freeNum != null) W.freeNum = d.userInfo.freeNum;
      if (d.battleInfo && d.battleInfo.curStage != null) {
        W.stage = { curStage: d.battleInfo.curStage, curHp: d.battleInfo.baseHp };
        W.maxStage = Math.max(W.maxStage || 0, d.battleInfo.curStage);
      }
      if (d.stageInfo) {
        W.stage = { curStage: d.stageInfo.curStage, curHp: d.stageInfo.curHp };
        W.maxStage = Math.max(W.maxStage || 0, d.stageInfo.curStage);
      }
      if (d.battleSkill) W.battleSkill = d.battleSkill;
      if (d.status === 20) W.battleOver = true;
      if (d.status === 10) W.battleOver = false;
      var code = (j && j.code) || 0;
      if (code === 1042008 || code === 1042012) {
        W.rejectCode = code;
        W.rejectAt = Date.now();
        S.rejectUntil = Date.now() + 120000;
        log('服务端拒绝（code ' + code + '），暂停 2 分钟不再开新场');
      }
    } catch (e) {}
  }

  if (!W.__hooked) {
    W.__hooked = true;
    try {
      var of = window.fetch;
      window.fetch = function () {
        var args = arguments;
        return of.apply(this, args).then(function (resp) {
          try {
            var u = (typeof args[0] === 'string') ? args[0] : ((args[0] && args[0].url) || '');
            if (u.indexOf('/actgame/') >= 0) {
              resp.clone().json().then(function (j) { pick(u, j); }).catch(function () {});
            }
          } catch (e) {}
          return resp;
        });
      };
    } catch (e) {}
    try {
      var oo = XMLHttpRequest.prototype.open;
      var osend = XMLHttpRequest.prototype.send;
      XMLHttpRequest.prototype.open = function (m, u) {
        this.__gfUrl = u;
        return oo.apply(this, arguments);
      };
      XMLHttpRequest.prototype.send = function () {
        var self = this;
        this.addEventListener('load', function () {
          try {
            if ((self.__gfUrl || '').indexOf('/actgame/') >= 0) {
              pick(self.__gfUrl, JSON.parse(self.responseText));
            }
          } catch (e) {}
        });
        return osend.apply(this, arguments);
      };
    } catch (e) {}
  }

  // ==================== 3. 页面状态探测 ====================
  function q(sel) { return document.querySelector(sel); }

  function vis(el) {
    if (!el) return false;
    try {
      var r = el.getBoundingClientRect();
      var st = window.getComputedStyle(el);
      return r.width > 1 && r.height > 1 && st.display !== 'none' && st.visibility !== 'hidden';
    } catch (e) { return false; }
  }

  function txt(el) { return el ? (el.innerText || '').replace(/\s+/g, ' ').trim() : ''; }

  function state() {
    var out = { t: Date.now() };
    out.inBattle = vis(q('[class*="GameHUD-module_container"]'));

    var sp = q('[class*="SkillPanel-module_panel"]');
    var stp = q('[class*="Starter-module_skillsPanel"]');
    if (vis(sp) || vis(stp)) {
      var root = vis(sp) ? sp : stp;
      var cards = [].slice.call(root.querySelectorAll(
        '[class*="SkillPanel-module_skill-"], [class*="Starter-module_skill-"]')).filter(vis);
      out.skillPanel = cards.map(function (c, i) {
        return { i: i, txt: txt(c).slice(0, 160) };
      });
      out.skillPanelKind = vis(sp) ? 'stage' : 'starter';
    }

    var fl = q('[class*="Starter-module_skillList"]');
    if (vis(fl)) out.finalSkillList = txt(fl).slice(0, 200);

    out.limitAlter = vis(q('[class*="Starter-module_limitAlter"]'));
    out.confirmDlg = vis(q('[class*="finalSkillPayAlter"]'));
    out.result = vis(q('[class*="Result-module_modal"]'));
    out.treasure = vis(q('[class*="TreasureResult-module_modal"]'));
    out.speedDlg = vis(q('[class*="GameHUD-module_payAlter"]'));

    var cb = q('[class*="challengeButton"]');
    out.canChallenge = vis(cb);
    if (out.canChallenge) {
      out.challengeTxt = txt(cb).slice(0, 60);
      try {
        var r = cb.getBoundingClientRect();
        out.challengeOffscreen = (r.top + r.height / 2 > window.innerHeight) || (r.top + r.height / 2 < 0);
      } catch (e) { out.challengeOffscreen = false; }
    }

    if (out.inBattle) {
      var b = q('#js-target-treasure button');
      var claimable = false;
      if (b) {
        var br = b.getBoundingClientRect();
        claimable = br.width > 1 && br.height > 1;
      }
      out.hudClaimable = claimable;
    }

    out.freeNum = W.freeNum;
    out.stage = W.stage;
    out.panelReady = !!W.panelInfo;
    out.coin = coinBalance();
    return out;
  }

  function coinBalance() {
    try {
      var s = W.panelInfo && W.panelInfo.data && W.panelInfo.data.siteUserInfo;
      if (s && typeof s.coin === 'number') return s.coin;
    } catch (e) {}
    try {
      var ct = q('[class*="TopBar-module_coinText"]');
      if (ct) {
        var n = parseInt((ct.innerText || '').replace(/[^\d]/g, ''), 10);
        if (isFinite(n)) return n;
      }
    } catch (e) {}
    return null;
  }

  // ==================== 4. 动作 ====================
  function clickChallenge(st) {
    var b = q('[class*="challengeButton"]');
    if (!b) return false;
    try {
      if (st && st.challengeOffscreen) b.scrollIntoView({ block: 'center' });
    } catch (e) {}
    try { b.click(); return true; } catch (e) { return false; }
  }

  function isAutoBtn(el) {
    try {
      var cls = String(el.className || '');
      var bg = window.getComputedStyle(el).backgroundImage || '';
      if (/Starter-module_auto/.test(cls)) return true;
      if (/refresh-auto/i.test(bg)) return true;
      return false;
    } catch (e) { return false; }
  }

  function clickRandomSkill() {
    var scope = q('[class*="Starter-module_skillsPanel"]') || q('[class*="SkillPanel-module_panel"]') || document.body;
    var btn = null;
    var list = scope.querySelectorAll('button, [role="button"]');
    for (var i = 0; i < list.length; i++) {
      if (vis(list[i]) && isAutoBtn(list[i])) { btn = list[i]; break; }
    }
    if (!btn) {
      var all = document.querySelectorAll('button');
      for (var j = 0; j < all.length; j++) {
        if (vis(all[j]) && isAutoBtn(all[j])) { btn = all[j]; break; }
      }
    }
    if (!btn) return false;
    // 再确认一次：绝不点「刷新」（要鱼翅）
    try {
      var bg = window.getComputedStyle(btn).backgroundImage || '';
      if (/refresh-/i.test(bg) && !/refresh-auto/i.test(bg)) return false;
    } catch (e) {}
    try { btn.click(); return true; } catch (e) { return false; }
  }

  function scoreSkill(t) {
    var s = (t || '').replace(/\s+/g, '');
    if (s.indexOf('绝技') >= 0) return 60;
    if (s.indexOf('全部出战卡') >= 0 && s.indexOf('攻击力') >= 0) return 950;
    if (s.indexOf('基地血量') >= 0) return 900;
    if (s.indexOf('全部出战卡') >= 0 && s.indexOf('攻速') >= 0) return 880;
    if (s.indexOf('土系出战卡') >= 0 && s.indexOf('攻击力') >= 0) return 820;
    if (s.indexOf('土系出战卡') >= 0 && s.indexOf('攻速') >= 0) return 760;
    if (s.indexOf('土系出战卡') >= 0) return 620;
    if (s.indexOf('雷系出战卡') >= 0 && s.indexOf('攻击力') >= 0) return 700;
    if (s.indexOf('火系出战卡') >= 0 && s.indexOf('攻击力') >= 0) return 680;
    if (s.indexOf('冰系出战卡') >= 0 && s.indexOf('攻击力') >= 0) return 660;
    if (s.indexOf('风系出战卡') >= 0 && s.indexOf('攻击力') >= 0) return 660;
    if (s.indexOf('雷系出战卡') >= 0) return 520;
    if (s.indexOf('火系出战卡') >= 0) return 500;
    if (s.indexOf('冰系出战卡') >= 0) return 480;
    if (s.indexOf('风系出战卡') >= 0) return 470;
    if (s.indexOf('攻击力') >= 0) return 430;
    if (s.indexOf('攻速') >= 0) return 420;
    if (/传导|暴击|冰冻|横扫|眩晕/.test(s)) return 400;
    return 300;
  }

  function clickSkillAt(idx) {
    var cards = [].slice.call(document.querySelectorAll(
      '[class*="SkillPanel-module_skill-"], [class*="Starter-module_skill-"]')).filter(vis);
    var c = cards[idx];
    if (!c) return false;
    try { c.click(); return true; } catch (e) { return false; }
  }

  function clickFinalStart() {
    var list = q('[class*="Starter-module_skillList"]');
    if (!list) return false;

    function isBtn(el) { return el.matches('button, [role="button"]'); }

    function disabled(el) {
      try {
        if (el.disabled) return true;
        if (el.getAttribute && el.getAttribute('aria-disabled') === 'true') return true;
        if (/disabled/i.test(String(el.className || ''))) return true;
        if (window.getComputedStyle(el).pointerEvents === 'none') return true;
        var inner = el.querySelector && el.querySelector('button, [role="button"]');
        if (inner && (inner.disabled || inner.getAttribute('aria-disabled') === 'true')) return true;
      } catch (e) {}
      return false;
    }

    function candidates(root) {
      return [].slice.call(root.querySelectorAll(
        'button, [role="button"], [class*="footer"], [class*="Footer"], [class*="btn"], [class*="Btn"]'))
        .filter(function (b) {
          return vis(b) && !b.closest('[class*="_skill-"]') &&
            (isBtn(b) || /btn|Btn|footer|Footer|confirm|Confirm|start|Start/.test(String(b.className || '')));
        });
    }

    var scope = list, found = [], hops = 0;
    while (scope && hops < 6) {
      found = candidates(scope);
      if (found.length) break;
      scope = scope.parentElement;
      hops++;
    }

    var all = [].slice.call(document.querySelectorAll('button, [role="button"]'))
      .filter(function (b) { return vis(b) && !b.closest('[class*="_skill-"]'); });

    var KEY = [/^开始/, /^确认/, /^确定/, /出战/, /进入战斗/, /^战斗/, /^立即/, /开始/, /确认/, /出战/, /进入/];

    function choose(arr) {
      var real = arr.filter(isBtn);
      for (var i = 0; i < KEY.length; i++) {
        for (var k = 0; k < real.length; k++) {
          if (KEY[i].test(txt(real[k]))) return real[k];
        }
      }
      for (var f = 0; f < real.length; f++) {
        if (/footer/i.test(String(real[f].className || ''))) return real[f];
      }
      for (var m = 0; m < KEY.length; m++) {
        for (var n = 0; n < arr.length; n++) {
          if (KEY[m].test(txt(arr[n]))) return arr[n];
        }
      }
      if (real.length === 1) return real[0];
      if (arr.length === 1) return arr[0];
      return null;
    }

    var btn = choose(found) || choose(all);
    if (!btn) return false;
    if (disabled(btn)) return false;
    try { btn.click(); return true; } catch (e) { return false; }
  }

  function closeLimitAlter() {
    var m = q('[class*="Starter-module_limitAlter"]');
    if (!m) return false;
    var c = m.querySelector('[class*="Starter-module_close"]');
    if (c) { try { c.click(); return true; } catch (e) {} }
    return false;
  }

  function clickResult() {
    var b = q('[class*="Result-module_btn"]');
    if (b) { try { b.click(); return 'result-btn'; } catch (e) {} }
    var c = q('[class*="TreasureResult-module_close"]');
    if (c) { try { c.click(); return 'treasure-close'; } catch (e) {} }
    return null;
  }

  function claimTreasure() {
    var b = q('#js-target-treasure button');
    if (!b) return false;
    var r = b.getBoundingClientRect();
    if (r.width < 1 || r.height < 1) return false;
    try { b.click(); return true; } catch (e) { return false; }
  }

  // ==================== 5. 编排（对应 bot.py 的 _try_start_battle 一轮） ====================
  function log(msg) {
    try {
      S.logs.push({ t: Date.now(), m: msg });
      if (S.logs.length > 40) S.logs.shift();
      console.log('[GF]', msg);
    } catch (e) {}
    render();
  }

  function stop(reason) {
    S.running = false;
    S.stopReason = reason || '';
    log('停止：' + (reason || '手动停止'));
  }

  function start() {
    S.running = true;
    S.stopReason = '';
    S.challengeTries = 0;
    log('开始挂机');
  }

  function gateChallenge(st) {
    var wm = { freeNum: st.freeNum, panelReady: st.panelReady };
    var t = st.challengeTxt || '';
    var hydrated = wm.panelReady && wm.freeNum !== undefined && wm.freeNum !== null;
    var btnReady = (t.indexOf('关') >= 0) || /\d/.test(t);
    if (!hydrated || !btnReady) {
      if (Date.now() - S.lastReadyLog > 5000) {
        S.lastReadyLog = Date.now();
        log('等待游戏数据就绪（freeNum=' + wm.freeNum + '，按钮="' + t + '"）');
      }
      return { ok: false, why: 'not-ready' };
    }
    if (t.indexOf('关') >= 0) {
      return { ok: true, why: t, paid: 'free' };
    }
    var nums = t.match(/\d+/g) || [];
    var cost = nums.length ? parseInt(nums[nums.length - 1], 10) : 10;
    if (!CFG.coinPlay) {
      stop('免费次数已用尽（按钮：' + t + '），未开启银币续打');
      return { ok: false, why: 'no-free' };
    }
    var coin = st.coin;
    if (coin === null || coin === undefined) {
      stop('免费次数已用尽，且读不到银币余额，为安全起见停止');
      return { ok: false, why: 'no-coin-data' };
    }
    if (coin < cost) {
      stop('免费次数与银币均不足（银币 ' + coin + ' < ' + cost + '）');
      return { ok: false, why: 'no-coin' };
    }
    return { ok: true, why: t + ' / 银币 ' + coin, paid: 'coin' };
  }

  function tick() {
    if (!S.running) { render(); return; }
    var now = Date.now();
    if (now < S.rejectUntil) {
      S.lastTick = now;
      render();
      return;
    }
    var st = state();

    if (st.limitAlter) {
      closeLimitAlter();
      log('卡组不足提示（需 9 张出战卡，请去编队配满）已关闭');
      return;
    }
    if (st.speedDlg || st.confirmDlg) {
      if (CFG.stopOnPayDialog) stop('出现付费弹窗（加速 / 绝技），已停手避免误点');
      else log('付费弹窗在显示中，已跳过（不会点击）');
      return;
    }
    if (st.skillPanel && st.skillPanel.length) {
      if (now - S.lastSkillAt < 1200) return;
      S.lastSkillAt = now;
      if (CFG.skillMode === 'off') { log('检测到技能三选一（已关闭自动选择，请手动点）'); return; }
      if (CFG.skillMode === 'random' && clickRandomSkill()) {
        S.skills++;
        log('技能三选一 → 一键随机选择');
        return;
      }
      var scores = st.skillPanel.map(function (c) { return scoreSkill(c.txt); });
      var best = 0;
      for (var i = 1; i < scores.length; i++) if (scores[i] > scores[best]) best = i;
      if (clickSkillAt(best)) {
        S.skills++;
        log('技能三选一 → 选 #' + (best + 1) + '（' + scores[best] + '分）' + st.skillPanel[best].txt.slice(0, 40));
      }
      return;
    }
    if (st.finalSkillList) {
      if (now - S.lastFinalClickAt < CFG.finalClickCooldownMs) return;
      S.lastFinalClickAt = now;
      if (clickFinalStart()) log('确认技能 → 已点开始战斗');
      else log('未找到可点的「开始战斗」按钮');
      return;
    }
    if (st.inBattle) {
      if (CFG.autoClaim && st.hudClaimable && now - S.lastClaimAt > 1500) {
        S.lastClaimAt = now;
        if (claimTreasure()) { S.claims++; log('战斗中宝箱 → 已领取'); }
      }
      return;
    }
    if (st.result || st.treasure) {
      if (S.resultHold) return;                 // 同一个结算弹窗只算一次（点完等它自己关）
      if (now - S.lastResultAt < 1200) return;
      S.lastResultAt = now;
      var r = clickResult();
      if (r) { S.resultHold = true; S.rounds++; log('第 ' + S.rounds + ' 局结算 → ' + r); }
      return;
    }
    S.resultHold = false;
    if (st.canChallenge) {
      var g = gateChallenge(st);
      if (!g.ok) {
        if (g.why === 'not-ready') return;
        return;
      }
      if (now - S.lastChallengeAt < 4000) return;
      if (S.challengeTries >= CFG.maxChallengeRetries) {
        stop('「开启挑战」连续点击 ' + S.challengeTries + ' 次仍未进战斗，停止（可能是卡组/网络问题）');
        return;
      }
      S.lastChallengeAt = now;
      S.challengeTries++;
      if (clickChallenge(st)) {
        log('已点「开启挑战」（' + g.why + (g.paid === 'coin' ? '，本场消耗银币' : '') + '）');
      }
      return;
    }
  }

  // 战斗开始/结束后重置重试计数
  function resetChallengeTries() { S.challengeTries = 0; }

  // ==================== 6. 面板 ====================
  var panelEl = null;

  function buildPanel() {
    if (document.getElementById('gf9_panel')) { panelEl = document.getElementById('gf9_panel'); return; }
    var st = document.createElement('style');
    st.textContent =
      '#gf9_panel{position:fixed;top:10px;right:8px;z-index:999999;width:238px;max-height:76vh;overflow-y:auto;background:rgba(22,25,34,.93);border:1px solid rgba(255,255,255,.14);border-radius:14px;box-shadow:0 8px 24px rgba(0,0,0,.35);font:11px/1.45 sans-serif;color:#F3F4F6}' +
      '#gf9_panel .hd{background:rgba(255,255,255,.06);padding:7px 10px;font-weight:700;display:flex;justify-content:space-between;align-items:center}' +
      '#gf9_panel .bd{padding:7px 10px}' +
      '#gf9_panel .row{display:flex;justify-content:space-between;align-items:center;margin:3px 0}' +
      '#gf9_panel .k{color:#9CA3AF}' +
      '#gf9_panel .btns{display:grid;grid-template-columns:1fr 1fr;gap:6px;margin-top:8px}' +
      '#gf9_panel button{border:0;border-radius:8px;padding:6px 0;color:#fff;font-weight:700;font-size:11px}' +
      '#gf9_panel .sec{border-top:1px solid rgba(255,255,255,.1);margin-top:6px;padding-top:6px}' +
      '#gf9_panel .sec h4{margin:0 0 5px;font-size:11px;font-weight:700;color:#F3F4F6;display:flex;justify-content:space-between}' +
      '#gf9_panel .sec h4 span{color:#FF6A3D;font-size:10px;font-weight:400}' +
      '#gf9_panel input[type=checkbox]{-webkit-appearance:none;appearance:none;width:34px;height:18px;background:#3F4551;border-radius:9px;position:relative;outline:none;transition:.15s;margin:0}' +
      '#gf9_panel input[type=checkbox]:checked{background:#FF6A3D}' +
      '#gf9_panel input[type=checkbox]:after{content:"";position:absolute;top:2px;left:2px;width:14px;height:14px;border-radius:50%;background:#fff;transition:.15s}' +
      '#gf9_panel input[type=checkbox]:checked:after{left:18px}' +
      '#gf9_panel input[type=range]{-webkit-appearance:none;appearance:none;width:92px;height:4px;background:#3F4551;border-radius:2px;outline:none;margin:0}' +
      '#gf9_panel input[type=range]::-webkit-slider-thumb{-webkit-appearance:none;width:12px;height:12px;border-radius:50%;background:#FF6A3D}' +
      '#gf9_panel .val{color:#E5E7EB;font-weight:700;min-width:38px;text-align:right}' +
      '#gf9_panel .sline{display:flex;align-items:center;gap:5px}' +
      '#gf9_panel .sbtn{background:#374151;border-radius:7px;padding:3px 8px;color:#fff;font-size:10px;font-weight:700}' +
      '#gf9_log{max-height:96px;overflow-y:auto;color:#9CA3AF;font-size:10px;line-height:1.35;margin-top:6px;border-top:1px solid rgba(255,255,255,.1);padding-top:5px}';
    document.head.appendChild(st);

    var el = document.createElement('div');
    el.id = 'gf9_panel';
    el.innerHTML =
      '<div class="hd"><span>🐟 保卫鱼娘</span><span id="gf9_fold" style="background:rgba(255,255,255,.16);padding:0 7px;border-radius:6px;cursor:pointer">＋</span></div>' +
      '<div class="bd">' +
      '<div class="row"><span class="k">状态</span><b id="gf9_run">待机</b></div>' +
      '<div class="row"><span class="k">局数 / 技能 / 宝箱</span><b id="gf9_stat">0 / 0 / 0</b></div>' +
      '<div class="row"><span class="k">免费次数</span><b id="gf9_free">–</b></div>' +
      '<div class="row"><span class="k">银币</span><b id="gf9_coin">–</b></div>' +
      '<div class="row"><span class="k">关卡</span><b id="gf9_stage">–</b></div>' +
      '<div class="sec"><h4>流程 <span>点即生效</span></h4>' +
      '<div class="row"><span class="k">自动开跑 / 续场</span><input type="checkbox" id="gf9_s_auto"></div>' +
      '<div class="row"><span class="k">自动领宝箱</span><input type="checkbox" id="gf9_s_claim"></div>' +
      '<div class="row"><span class="k">免费用尽用银币</span><input type="checkbox" id="gf9_s_coin"></div>' +
      '<div class="row"><span class="k">技能策略</span><span class="sbtn" id="gf9_s_mode">一键随机</span></div>' +
      '</div>' +
      '<div class="sec"><h4>数值 <span>引擎 v2</span></h4>' +
      '<div class="row"><span class="k">伤害倍率</span><span class="sline"><input type="range" min="100" max="2000" step="50" id="gf9_s_dmg"><b class="val" id="gf9_s_dmgv">100%</b></span></div>' +
      '<div class="row"><span class="k">我方攻速</span><span class="sline"><input type="range" min="100" max="1000" step="25" id="gf9_s_atk"><b class="val" id="gf9_s_atkv">100%</b></span></div>' +
      '<div class="row"><span class="k">怪物移速</span><span class="sline"><input type="range" min="0" max="100" step="5" id="gf9_s_spd"><b class="val" id="gf9_s_spdv">100%</b></span></div>' +
      '<div class="row"><span class="k">锁血（基地不掉血）</span><input type="checkbox" id="gf9_s_lock"></div>' +
      '<div class="row"><span class="k">秒杀（伤害=敌血）</span><input type="checkbox" id="gf9_s_one"></div>' +
      '</div>' +
      '<div id="gf9_log"></div>' +
      '<div class="btns"><button id="gf9_go" style="background:#FF6A3D">▶ 开跑</button><button id="gf9_halt" style="background:#374151">■ 停止</button></div>' +
      '</div>';
    document.body.appendChild(el);
    panelEl = el;

    el.querySelector('#gf9_fold').onclick = function () {
      if (el.className === 'min') { el.className = ''; this.textContent = '－'; }
      else { el.className = 'min'; this.textContent = '＋'; }
      var bd = el.querySelector('.bd');
      bd.style.display = el.className === 'min' ? 'none' : 'block';
    };
    el.querySelector('#gf9_go').onclick = function () { start(); };
    el.querySelector('#gf9_halt').onclick = function () { stop('手动停止'); };
    bindSettings(el);
    render();
  }

  // 面板里的所有开关 / 滑杆：改 CFG → 存 localStorage → 同步给引擎（无需回模块设置页）
  function bindSettings(el) {
    var $ = function (id) { return el.querySelector('#' + id); };
    var auto = $('gf9_s_auto'), claim = $('gf9_s_claim'), coin = $('gf9_s_coin');
    var lock = $('gf9_s_lock'), one = $('gf9_s_one');
    var dmg = $('gf9_s_dmg'), atk = $('gf9_s_atk'), spd = $('gf9_s_spd');
    var modeBtn = $('gf9_s_mode');
    if (!auto || !dmg || !modeBtn) return;

    function paint() {
      auto.checked = !!CFG.autoRun;
      claim.checked = !!CFG.autoClaim;
      coin.checked = !!CFG.coinPlay;
      lock.checked = !!CFG.lockHp;
      one.checked = !!CFG.oneHit;
      dmg.value = CFG.dmgPct;
      atk.value = CFG.atkPct;
      spd.value = CFG.enemySpdPct;
      $('gf9_s_dmgv').textContent = CFG.dmgPct + '%';
      $('gf9_s_atkv').textContent = CFG.atkPct + '%';
      $('gf9_s_spdv').textContent = CFG.enemySpdPct + '%';
      modeBtn.textContent = (CFG.skillMode === 'random' ? '一键随机' : (CFG.skillMode === 'score' ? '按评分' : '不自动'));
    }
    function commit(msg) {
      persistCfg();
      pushEngineCfg();
      paint();
      if (msg) log(msg);
      render();
    }
    auto.onchange = function () { CFG.autoRun = this.checked; commit('自动开跑：' + (this.checked ? '开' : '关')); };
    claim.onchange = function () { CFG.autoClaim = this.checked; commit('自动领宝箱：' + (this.checked ? '开' : '关')); };
    coin.onchange = function () { CFG.coinPlay = this.checked; commit('银币续打：' + (this.checked ? '开' : '关')); };
    lock.onchange = function () { CFG.lockHp = this.checked; commit('锁血：' + (this.checked ? '开' : '关')); };
    one.onchange = function () { CFG.oneHit = this.checked; commit('秒杀：' + (this.checked ? '开' : '关')); };
    dmg.oninput = function () { CFG.dmgPct = parseInt(this.value, 10); $('gf9_s_dmgv').textContent = CFG.dmgPct + '%'; pushEngineCfg(); };
    atk.oninput = function () { CFG.atkPct = parseInt(this.value, 10); $('gf9_s_atkv').textContent = CFG.atkPct + '%'; pushEngineCfg(); };
    spd.oninput = function () { CFG.enemySpdPct = parseInt(this.value, 10); $('gf9_s_spdv').textContent = CFG.enemySpdPct + '%'; pushEngineCfg(); };
    dmg.onchange = function () { commit('伤害倍率 ' + CFG.dmgPct + '%'); };
    atk.onchange = function () { commit('攻速 ' + CFG.atkPct + '%（单卡上限 5 发/秒）'); };
    spd.onchange = function () { commit('怪物移速 ' + CFG.enemySpdPct + '%'); };
    modeBtn.onclick = function () {
      CFG.skillMode = (CFG.skillMode === 'random' ? 'score' : (CFG.skillMode === 'score' ? 'off' : 'random'));
      commit('技能策略：' + (CFG.skillMode === 'random' ? '一键随机' : (CFG.skillMode === 'score' ? '按评分' : '不自动')));
    };
    paint();
    window.__GF9_REPAINT = paint;   // 引擎「关数值」时回调它，让滑杆同步回 100%
  }

  function render() {
    if (!panelEl) return;
    try {
      var run = panelEl.querySelector('#gf9_run');
      run.textContent = S.running ? '挂机中' : (S.stopReason ? '已停止' : '待机');
      run.style.color = S.running ? '#34D399' : (S.stopReason ? '#F87171' : '#E5E7EB');
      panelEl.querySelector('#gf9_stat').textContent = S.rounds + ' / ' + S.skills + ' / ' + S.claims;
      panelEl.querySelector('#gf9_free').textContent = (W.freeNum === null || W.freeNum === undefined) ? '–' : String(W.freeNum);
      var coin = coinBalance();
      panelEl.querySelector('#gf9_coin').textContent = coin === null ? '–' : String(coin);
      var stg = W.stage || {};
      panelEl.querySelector('#gf9_stage').textContent = stg.curStage != null ? String(stg.curStage) : '–';
      var logBox = panelEl.querySelector('#gf9_log');
      var lines = [];
      for (var i = S.logs.length - 6; i < S.logs.length; i++) {
        if (i >= 0) lines.push(S.logs[i].m);
      }
      logBox.innerHTML = lines.join('<br>');
      if (S.stopReason && !S.running) logBox.innerHTML += '<br><span style="color:#F87171">' + S.stopReason + '</span>';
    } catch (e) {}
  }

  // ==================== 7. 启动 ====================
  window.__GF9 = {
    cfg: CFG,
    state: S,
    start: start,
    stop: stop,
    log: log,
    repaint: function () { try { if (window.__GF9_REPAINT) window.__GF9_REPAINT(); } catch (e) {} },
    cmd: function (c) {
      if (c === 'start') start();
      else if (c === 'stop') stop('外部命令停止');
      else if (c === 'status') return state();
      return true;
    }
  };

  setInterval(function () {
    if (!document.getElementById('gf9_panel')) {
      if (document.body && document.head) buildPanel();
      return;
    }
    var now = Date.now();
    if (now - S.lastTick < CFG.tickMs) return;
    S.lastTick = now;
    // 进入战斗后重置挑战重试计数，避免多局累计
    var s = state();
    if (s.inBattle && S.challengeTries) resetChallengeTries();
    tick();
    render();
  }, 500);

  if (CFG.autoRun) {
    setTimeout(function () { if (!S.running) start(); }, 2500);
  }

  console.log('[GF] guardfish helper loaded, cfg=', CFG);
})();
