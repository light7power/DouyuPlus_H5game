/*
 * 保卫鱼娘 · 引擎数值层（guardfish_engine.js）
 * 版本：v2（按线上真实包反编译校正，替换 1.0.8 的“字段名猜测”实现）
 *
 * 依据：斗鱼活动页 https://www.douyu.com/pages/vibe-lab-act202606-game/mine 的前端包
 *       shark2.douyucdn.cn/front-publish/vibe-lab-master/act202606-game/assets/index-*.js
 *       BattleLoop（压缩类名 _r，管理器 ga 上暴露为 manager.loop）真实成员与算法：
 *
 *   coreHp                                 基地血量；构造时 = config.battle.baseCoreHp
 *   _computeBaseDamage(card)               = card.attack * modifiers.resolveOne('global_attack_mul') * camp_attack_mul_<阵营>
 *   _resolveAttackSpeedMul(camp)           = modifiers('global_attack_speed_mul') * camp_attack_speed_mul_<阵营>
 *   冷却                                    = Math.max(0.2, card.attackSpeed / 上面的倍率 / 1000)  ← 单卡上限 5 发/秒
 *   _dealDamage(enemy, dmg, cardId, isCrit) actual = Math.min(Math.max(1, Math.floor(dmg)), enemy.currentHp)
 *                                          所有普攻 / 闪电分叉 / 风系横排的伤害都汇到这里（唯一伤害入口）
 *   _checkEnemiesReachedCore()             pathProgress >= 1 的每只怪：coreHp -= 1（按只数，不看伤害）；
 *                                          coreHp <= 0 → running = false + onBattleEnded(false)
 *   _updateEnemyMovement(dt)               敌人没有 speed 字段！
 *                                          pathProgress < 0.5 时 += ENTRY_PROGRESS_RATE(1) * dt
 *                                          之后          += 0.5/16 * (controlState.slow ?? 1) * dt
 *                                          冻住则整只跳过（controlState.freeze）
 *   applyClearScreen()                     全场清怪（对 boss 只造成 clearScreenBossHp 点伤害）
 *   tick(ts)                               100ms 定步长驱动，_doTick(0.1)
 *
 * 因此本层的 5 个接管点全部是“真实方法”，不再依赖字段名匹配：
 *   伤害倍率 → 包 _dealDamage（乘 dmgMul；秒杀则直接取 enemy.currentHp）
 *   我方攻速 → 包 _resolveAttackSpeedMul（乘 atkMul，受 0.2s 冷却下限约束）
 *   怪物移速 → 包 _updateEnemyMovement（按增量缩比 pathProgress，0% = 原地不动）
 *   锁血     → 包 _checkEnemiesReachedCore（进入前先把 coreHp 抬满，回来后再抬一次并刷 HUD）
 *   本关清屏 → 临时把 clearScreenBossHp 抬到极大值后调 applyClearScreen()
 */
(function () {
  'use strict';
  if (window.__GF9_ENGINE_ACTIVE__) return;
  window.__GF9_ENGINE_ACTIVE__ = true;

  var E = {
    enabled: true,
    loop: null,
    mgr: null,
    comp: '',
    found: false,
    dmgMul: 1,
    oneHit: false,
    lockHp: false,
    atkMul: 1,
    enemySpdMul: 1,
    fullHp: 0,
    diag: null,
    err: '',
    wrapped: { dmg: false, atk: false, move: false, core: false, base: false },
    stats: { dmgHits: 0, oneHitKills: 0, hpRestores: 0, deadSaves: 0, atkHits: 0, moveFrames: 0, clears: 0 },
    _lastScan: 0
  };

  // ==================== 配置 ====================
  function readCfg() {
    var c = window.__GF_CFG || {};
    E.enabled = c.engineOn === undefined ? true : !!c.engineOn;
    var dmgPct = Number(c.dmgPct);
    E.dmgMul = (isFinite(dmgPct) && dmgPct > 0) ? dmgPct / 100 : 1;
    E.oneHit = !!c.oneHit;
    E.lockHp = !!c.lockHp;
    var atkPct = Number(c.atkPct);
    E.atkMul = (isFinite(atkPct) && atkPct > 0) ? atkPct / 100 : 1;
    var spdPct = Number(c.enemySpdPct);
    E.enemySpdMul = (isFinite(spdPct) && spdPct >= 0) ? spdPct / 100 : 1;
  }
  readCfg();
  setInterval(readCfg, 1000);

  function log(m) {
    try {
      if (window.__GF9 && typeof window.__GF9.log === 'function') window.__GF9.log('[引擎] ' + m);
    } catch (e) {}
  }

  // ==================== 找 BattleLoop ====================
  function resolveTarget(c) {
    if (!c || typeof c !== 'object') return null;
    try {
      if (typeof c.coreHp === 'number' && c.config && c.config.battle && c.callbacks) {
        return { loop: c, mgr: null, kind: 'loop' };
      }
    } catch (e) {}
    try {
      var l = c.loop;
      if (l && typeof l === 'object' && typeof l.coreHp === 'number' && l.config && l.config.battle) {
        return { loop: l, mgr: c, kind: 'manager' };
      }
    } catch (e) {}
    return null;
  }

  function scanTree() {
    var res = { fibers: 0, refs: 0, best: 0, comp: '', err: null };
    try {
      var hook = window.__REACT_DEVTOOLS_GLOBAL_HOOK__ || {};
      var roots = hook.__roots || {};
      var starts = [];
      for (var id in roots) {
        var fr = roots[id];
        if (fr && fr.current) starts.push(fr.current);
      }
      if (!starts.length) {
        var FK = ['__reactFiber$', '__reactInternalInstance$'];
        var keyOf = function (el) {
          try {
            var ks = Object.keys(el);
            for (var i = 0; i < ks.length; i++) {
              for (var j = 0; j < FK.length; j++) if (ks[i].indexOf(FK[j]) === 0) return ks[i];
            }
          } catch (e) {}
          return null;
        };
        var el = document.querySelector('#js-game-root canvas, canvas, [class*="GameHUD-module_container"]');
        var k2 = el ? keyOf(el) : null;
        if (!k2) {
          try {
            var all = document.querySelectorAll('*');
            for (var a = 0; a < all.length; a++) {
              var kk = keyOf(all[a]);
              if (kk) { el = all[a]; k2 = kk; break; }
            }
          } catch (e) {}
        }
        if (el && k2) {
          var f = el[k2];
          while (f && f.return) f = f.return;
          if (f) starts.push(f);
        }
      }

      var best = null, bestScore = 0, bestName = '';
      var seen = new Set();
      var queue = starts.slice();
      var qi = 0, visited = 0;
      while (qi < queue.length && visited < 60000) {
        var fib = queue[qi++];
        visited++;
        if (!fib || seen.has(fib)) continue;
        seen.add(fib);
        res.fibers++;
        try {
          var h = fib.memoizedState, hc = 0;
          while (h && hc < 4000) {
            try {
              var v = h.memoizedState;
              if (v && typeof v === 'object' && 'current' in v) {
                res.refs++;
                var t = resolveTarget(v.current);
                if (t) {
                  var sc = t.kind === 'loop' ? 10 : 9;
                  if (sc > bestScore) {
                    bestScore = sc;
                    best = v;
                    bestName = (fib.type && (fib.type.name || fib.type.displayName)) || 'fn';
                  }
                }
              }
            } catch (e) {}
            h = h.next;
            hc++;
          }
        } catch (e) {}
        if (fib.child) queue.push(fib.child);
        if (fib.sibling) queue.push(fib.sibling);
      }
      res.best = bestScore;
      res.comp = bestName;
      if (best) {
        var tt = resolveTarget(best.current);
        E.mgr = best;
        E.loop = tt ? tt.loop : null;
        E.comp = bestName;
        E.found = !!(E.loop && typeof E.loop.coreHp === 'number');
      }
    } catch (e) {
      res.err = String(e);
    }
    E.diag = res;
    return res;
  }

  function ensureLoop() {
    if (window.__GF9_LOOP_HINT && typeof window.__GF9_LOOP_HINT.coreHp === 'number') {
      E.loop = window.__GF9_LOOP_HINT;
      E.found = true;
      if (!E.comp) E.comp = 'hint';
      return E.loop;
    }
    var t = E.mgr ? resolveTarget(E.mgr.current) : null;
    if (!t) {
      var now = Date.now();
      if (!E._lastScan || now - E._lastScan > 1500) {
        E._lastScan = now;
        scanTree();
      }
    }
    if (E.loop && typeof E.loop.coreHp === 'number') return E.loop;
    return null;
  }

  function protoMethod(loop, name) {
    try {
      if (typeof loop[name] === 'function') return loop[name];
      var p = Object.getPrototypeOf(loop);
      if (p && typeof p[name] === 'function') return p[name];
    } catch (e) {}
    return null;
  }

  // ==================== 1) 伤害：接管 _dealDamage ====================
  function wrapDamage(loop) {
    if (loop.__gfV2Dmg) return;
    var orig = protoMethod(loop, '_dealDamage');
    if (!orig) return;
    var fn = orig.bind(loop);
    loop._dealDamage = function (enemy, damage, cardId, isCrit) {
      var d = damage;
      try {
        if (E.enabled && enemy && typeof enemy.currentHp === 'number' && enemy.currentHp > 0) {
          if (E.oneHit) {
            d = enemy.currentHp;
            E.stats.oneHitKills++;
          } else if (E.dmgMul !== 1 && typeof damage === 'number' && isFinite(damage)) {
            d = damage * E.dmgMul;
          }
        }
        E.stats.dmgHits++;
      } catch (e) { E.err = String(e); }
      return fn(enemy, d, cardId, isCrit);
    };
    loop.__gfV2Dmg = true;
    E.wrapped.dmg = true;
  }

  // ==================== 2) 攻速：接管 _resolveAttackSpeedMul ====================
  function wrapAtkSpeed(loop) {
    if (loop.__gfV2Atk) return;
    var orig = protoMethod(loop, '_resolveAttackSpeedMul');
    if (!orig) return;
    var fn = orig.bind(loop);
    loop._resolveAttackSpeedMul = function (camp) {
      var v = fn(camp);
      try {
        if (E.enabled && E.atkMul !== 1) {
          E.stats.atkHits++;
          if (typeof v === 'number' && isFinite(v) && v > 0) return v * E.atkMul;
        }
      } catch (e) { E.err = String(e); }
      return v;
    };
    loop.__gfV2Atk = true;
    E.wrapped.atk = true;
  }

  // ==================== 3) 怪物移速：接管 _updateEnemyMovement ====================
  // 官方实现里敌人没有 speed 字段，只有 pathProgress 增量；这里对「本帧增量」做缩比。
  function wrapMove(loop) {
    if (loop.__gfV2Move) return;
    var orig = protoMethod(loop, '_updateEnemyMovement');
    if (!orig) return;
    var fn = orig.bind(loop);
    loop._updateEnemyMovement = function (dt) {
      var mul = E.enemySpdMul;
      var snap = null;
      try {
        if (E.enabled && mul !== 1 && this && this.enemies && this.enemies.length) {
          snap = [];
          for (var i = 0; i < this.enemies.length; i++) {
            var en = this.enemies[i];
            if (en && typeof en.pathProgress === 'number') snap.push(en, en.pathProgress);
          }
        }
      } catch (e) { E.err = String(e); }
      var r = fn(dt);
      if (snap && snap.length) {
        try {
          for (var j = 0; j < snap.length; j += 2) {
            var e2 = snap[j], p0 = snap[j + 1];
            if (!e2 || typeof e2.pathProgress !== 'number') continue;
            e2.pathProgress = p0 + (e2.pathProgress - p0) * mul;
            if (e2.pathProgress > 1) e2.pathProgress = 1;
          }
          E.stats.moveFrames++;
        } catch (e) { E.err = String(e); }
      }
      return r;
    };
    loop.__gfV2Move = true;
    E.wrapped.move = true;
  }

  // ==================== 4) 锁血：接管 _checkEnemiesReachedCore ====================
  function fullHpOf(loop) {
    var cfgMax = 0;
    try { cfgMax = (loop.config && loop.config.battle && loop.config.battle.baseCoreHp) || 0; } catch (e) {}
    if (cfgMax > E.fullHp) E.fullHp = cfgMax;
    return E.fullHp || cfgMax || 20;
  }

  function wrapCoreCheck(loop) {
    if (loop.__gfV2Core) return;
    var orig = protoMethod(loop, '_checkEnemiesReachedCore');
    if (!orig) return;
    var fn = orig.bind(loop);
    loop._checkEnemiesReachedCore = function () {
      var full = 0, before = 0;
      try {
        if (E.enabled && E.lockHp) {
          full = fullHpOf(this);
          before = this.coreHp;
          // 先把血抬满，避免原实现走到 coreHp<=0 直接判负
          if (typeof before === 'number' && before < full) this.coreHp = full;
        }
      } catch (e) { E.err = String(e); }
      var r = fn();
      try {
        if (E.enabled && E.lockHp && full) {
          if (this.coreHp < full) {
            this.coreHp = full;
            if (this.callbacks && typeof this.callbacks.onCoreHpChanged === 'function') {
              this.callbacks.onCoreHpChanged(full, full);
            }
            E.stats.hpRestores++;
            if (before <= 0) E.stats.deadSaves++;
          }
        }
      } catch (e) { E.err = String(e); }
      return r;
    };
    loop.__gfV2Core = true;
    E.wrapped.core = true;
  }

  // ==================== 5) 本关清屏（免费版绝技） ====================
  function clearScreen() {
    var loop = ensureLoop();
    if (!loop) return { ok: false, reason: 'no-loop' };
    try {
      var keep = loop.clearScreenBossHp;
      loop.clearScreenBossHp = 1e9; // 让 boss 也一起吃满伤害
      if (typeof loop.applyClearScreen === 'function') loop.applyClearScreen();
      else if (E.mgr && E.mgr.current && typeof E.mgr.current.applyClearScreen === 'function') E.mgr.current.applyClearScreen();
      loop.clearScreenBossHp = keep;
      E.stats.clears++;
      return { ok: true, enemies: (loop.enemies || []).length, clears: E.stats.clears };
    } catch (e) {
      E.err = String(e);
      return { ok: false, reason: String(e) };
    }
  }

  // ==================== 探测 ====================
  function probe() {
    var loop = ensureLoop();
    if (!loop) return { found: false, diag: E.diag, err: E.err };
    var out = { found: true, comp: E.comp, coreHp: loop.coreHp, baseCoreHp: fullHpOf(loop), running: loop.running };
    try {
      out.floor = loop.currentFloor;
      out.wave = loop.currentWave;
      out.enemies = (loop.enemies || []).length;
      out.cards = (loop.cards || []).length;
      out.cardCooldowns = (loop.cardCooldowns || []).slice(0, 6);
    } catch (e) {}
    try {
      var m = loop.modifiers;
      out.modifiers = m && typeof m.resolveOne === 'function' ? {
        global_attack_mul: m.resolveOne('global_attack_mul'),
        global_attack_speed_mul: m.resolveOne('global_attack_speed_mul'),
        base_hp_add: m.resolveOne('base_hp_add'),
        extra_projectile_count: m.resolveOne('extra_projectile_count')
      } : null;
    } catch (e) {}
    try {
      var p = Object.getPrototypeOf(loop);
      out.methods = ['_computeBaseDamage', '_dealDamage', '_resolveAttackSpeedMul', '_updateEnemyMovement',
        '_checkEnemiesReachedCore', '_checkFloorClear', 'applyClearScreen', 'advanceNextFloor', 'tick'
      ].map(function (k) { return k + ':' + (typeof protoMethod(loop, k) === 'function' ? 'Y' : 'N'); });
      out.protoKeys = p ? Object.getOwnPropertyNames(p).length : 0;
    } catch (e) {}
    try {
      var e0 = loop.enemies && loop.enemies[0];
      out.enemySample = e0 ? { keys: Object.keys(e0), pathProgress: e0.pathProgress, controlState: e0.controlState } : null;
    } catch (e) {}
    out.wrapped = E.wrapped;
    out.stats = E.stats;
    out.err = E.err;
    return out;
  }

  // ==================== 面板 ====================
  var box = null;

  function ensureBox() {
    if (box && box.parentNode) return box;
    var panel = document.getElementById('gf9_panel');
    if (!panel) { box = null; return null; }
    box = document.getElementById('gf9_engine_box');
    if (box && box.parentNode) return box;
    box = document.createElement('div');
    box.id = 'gf9_engine_box';
    box.style.cssText = 'margin-top:6px;border-top:1px solid rgba(255,255,255,.1);padding-top:5px;font-size:10px;color:#9CA3AF';
    box.innerHTML =
      '<div class="row" style="display:flex;justify-content:space-between"><span>引擎 v2</span><b id="gf9_eng_state">未连接</b></div>' +
      '<div class="row" style="display:flex;justify-content:space-between"><span>伤害 / 攻速 / 敌速</span><b id="gf9_eng_mul">–</b></div>' +
      '<div class="row" style="display:flex;justify-content:space-between"><span>锁血 / 已补</span><b id="gf9_eng_hp">–</b></div>' +
      '<div class="row" style="display:flex;justify-content:space-between"><span>接管 D/A/M/L</span><b id="gf9_eng_wrap">–</b></div>' +
      '<div class="btns" style="display:grid;grid-template-columns:1fr 1fr 1fr;gap:5px;margin-top:6px">' +
      '<button id="gf9_eng_probe" style="background:#2563EB">探测</button>' +
      '<button id="gf9_eng_clear" style="background:#B45309">清屏本关</button>' +
      '<button id="gf9_eng_off" style="background:#374151">关数值</button></div>';
    (panel.querySelector('.bd') || panel).appendChild(box);

    box.querySelector('#gf9_eng_probe').onclick = function () {
      var p = probe();
      var brief;
      try { brief = JSON.stringify(p).slice(0, 800); } catch (e) { brief = 'stringify-fail'; }
      log('探测：' + brief);
      try { console.log('[GF-ENGINE]', p); } catch (e) {}
    };
    box.querySelector('#gf9_eng_clear').onclick = function () {
      var r = clearScreen();
      log('清屏：' + JSON.stringify(r));
    };
    box.querySelector('#gf9_eng_off').onclick = function () {
      E.dmgMul = 1; E.oneHit = false; E.lockHp = false; E.atkMul = 1; E.enemySpdMul = 1;
      try {
        var g = window.__GF_CFG || (window.__GF_CFG = {});
        g.engineOn = false;
        g.dmgPct = 100; g.atkPct = 100; g.enemySpdPct = 100; g.lockHp = false; g.oneHit = false;
        var c = window.__GF9 && window.__GF9.cfg;
        if (c) { c.dmgPct = 100; c.atkPct = 100; c.enemySpdPct = 100; c.lockHp = false; c.oneHit = false; }
        if (window.__GF9 && window.__GF9.repaint) window.__GF9.repaint();
      } catch (e) {}
      log('数值改动已全部关掉（面板滑杆同步回 100%）');
    };
    return box;
  }

  function renderBox() {
    var b = ensureBox();
    if (!b) return;
    var st = b.querySelector('#gf9_eng_state');
    var mul = b.querySelector('#gf9_eng_mul');
    var hp = b.querySelector('#gf9_eng_hp');
    var wr = b.querySelector('#gf9_eng_wrap');
    if (!st) return;
    if (!E.enabled) {
      st.textContent = '已关闭';
      st.style.color = '#F87171';
    } else if (E.found) {
      st.textContent = '已连接 ' + (E.comp || '');
      st.style.color = '#34D399';
    } else {
      st.textContent = '待开局（开局后自动接管）';
      st.style.color = '#FBBF24';
    }
    mul.textContent = (E.oneHit ? '秒杀' : 'x' + E.dmgMul) + ' / x' + E.atkMul + ' / x' + E.enemySpdMul;
    hp.textContent = (E.lockHp ? '开' : '关') + ' / ' + E.stats.hpRestores;
    wr.textContent = (E.wrapped.dmg ? '1' : '0') + (E.wrapped.atk ? '1' : '0') + (E.wrapped.move ? '1' : '0') + (E.wrapped.core ? '1' : '0');
  }

  // ==================== 主循环 ====================
  setInterval(function () {
    try {
      if (!E.enabled) { renderBox(); return; }
      var loop = ensureLoop();
      if (!loop) { renderBox(); return; }
      wrapDamage(loop);
      wrapAtkSpeed(loop);
      wrapMove(loop);
      wrapCoreCheck(loop);
      renderBox();
    } catch (e) {
      E.err = String(e);
    }
  }, 300);

  window.__GF9_ENGINE = {
    state: E,
    probe: probe,
    scan: scanTree,
    clearScreen: clearScreen,
    get loop() { return E.loop; }
  };

  console.log('[GF-ENGINE] v2 loaded (real-field hooks: _dealDamage / _resolveAttackSpeedMul / _updateEnemyMovement / _checkEnemiesReachedCore)');
})();
