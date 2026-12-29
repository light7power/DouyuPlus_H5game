/* 麻友消消消引擎回归验证（node 直接跑，不需要真机）
 *
 *   node tools/verify-mahjong-engine.js
 *
 * 用官方包的字段形状 mock MatchSession / Match3DController：
 *   modelTypes = Map(itemId → "clock" | "lightningBolt" | "weekly")
 *   board[]    = {tokenId, itemId, pickup?}
 *   select(tokenId) → pickup 走 applyPickup / weekly 走 isWeekly 分支 / 普通走收集槽
 *   removeBoardTokens(ids) 内部 `if (token.pickup) return 0` 跳过道具牌
 * 断言 ① 自动消除的「道具 → 头像 → 普通」顺序 ② 一键清场是否先把道具/头像清掉，再批量移普通牌
 */
'use strict';
const path = require('path');
global.window = global;

function mkSession() {
  const calls = [];
  const board = [
    { tokenId: 'L:100:1', itemId: 100, pickup: 'clock' },         // 道具:时钟 → timer.add(10)
    { tokenId: 'L:101:1', itemId: 101, pickup: 'lightningBolt' }, // 道具:闪电 → removeCompleteTriples(1,true)
    { tokenId: 'L:200:1', itemId: 200 },                          // 主播头像 weekly（单张即消耗）
    { tokenId: 'L:201:1', itemId: 201 },
    { tokenId: 'L:201:2', itemId: 201 },
    { tokenId: 'L:201:3', itemId: 201 }
  ];
  const modelTypes = new Map([[100, 'clock'], [101, 'lightningBolt'], [200, 'weekly']]);
  const s = {
    modelTypes,
    level: { levelId: 106 },
    collector: { capacity: 20, length: 0 },
    resultResolver: { settled: false },
    goals: {
      _p: [{ id: 201, count: 3, collected: 0, remaining: 3 }],
      complete: false,
      progress() { return this._p; },
      recordMatch(id, n) { calls.push(['recordMatch', id, n]); }
    },
    snapshot() {
      return { levelId: 106, remainingMs: 270000, board: board.filter(Boolean), collector: [], goals: [], result: null };
    },
    isWeekly(itemId) { return this.modelTypes.get(Math.floor(Number(itemId))) === 'weekly'; },
    select(tid) {
      calls.push(['select', tid]);
      const i = board.findIndex(t => t && t.tokenId === tid);
      if (i >= 0) { board[i] = null; }
      return { accepted: true };
    },
    removeBoardTokens(ids) { calls.push(['removeBoardTokens', ids.slice()]); return ids.slice(); },
    finish(reason) { calls.push(['finish', reason]); return { outcome: 'success' }; }
  };
  return { s, calls };
}

require(path.join(__dirname, '..', 'DouyuPlus', 'app', 'src', 'main', 'assets', 'mahjong_engine.js'));
const E = global.window.__MJ_ENGINE;

let bad = 0;
function report(title, ok) {
  console.log((ok ? 'PASS  ' : 'FAIL  ') + title);
  if (!ok) { bad++; process.exitCode = 1; }
}

/* ---- ① 自动消除优先级 ---- */
(function testAutoStep() {
  const { s, calls } = mkSession();
  const ctl = { session: s, tokenNodes: {}, canPick: () => true,
                commitSelection(tid) { calls.push(['commitSelection', tid]); } };
  ['L:100:1', 'L:101:1', 'L:200:1', 'L:201:1', 'L:201:2', 'L:201:3'].forEach(id => { ctl.tokenNodes[id] = { name: id }; });
  E._st.ctl = ctl; E._st.session = s;
  for (const k of ['engineOn', 'autoMatch', 'eatPickup', 'pickWeekly']) { E.cfg[k] = true; }
  E.cfg.autoClear = false;

  E._st.lastPick = 0; E.step();
  const first = calls.filter(c => c[0] === 'commitSelection').pop();
  report('第 1 手落在道具牌（clock 100）', !!first && /L:100:1/.test(first[1]));

  s.select('L:100:1'); s.select('L:101:1');
  E._st.lastPick = 0; E.step();
  const second = calls.filter(c => c[0] === 'commitSelection').pop();
  report('道具清空后第 2 手落在头像牌（weekly 200）', !!second && /L:200:1/.test(second[1]));

  s.select('L:200:1');
  E._st.lastPick = 0; E.step();
  const third = calls.filter(c => c[0] === 'commitSelection').pop();
  report('头像清空后第 3 手才是普通三消（201）', !!third && /L:201/.test(third[1]));
})();

/* ---- ② 一键清场顺序：先道具、再头像、最后普通 ---- */
(function testClear() {
  const { s, calls } = mkSession();
  const ctl = { session: s, tokenNodes: {}, canPick: () => true,
                commitSelection(t) { calls.push(['commitSelection', t]); },
                renderStatus() {}, recycleAllTiles() {}, routeResult() {} };
  E._st.ctl = ctl; E._st.session = s;

  const txt = E.clear();
  const sel = calls.filter(c => c[0] === 'select').map(c => c[1]);
  const rm = calls.filter(c => c[0] === 'removeBoardTokens').pop();
  const idxHead = sel.indexOf('L:200:1');
  const rmIdx = calls.findIndex(c => c[0] === 'removeBoardTokens');
  report('清场先 select 了全部道具牌', sel.includes('L:100:1') && sel.includes('L:101:1'));
  report('清场 select 了头像牌 L:200:1', idxHead >= 0);
  report('头像牌在批量移除普通牌「之前」被清掉', idxHead >= 0 && idxHead < rmIdx);
  report('批量移除的 id 里不含道具/头像牌',
    !!rm && !rm[1].some(id => id === 'L:100:1' || id === 'L:101:1' || id === 'L:200:1'));
  report('普通牌 3 张全部交给 removeBoardTokens', !!rm && rm[1].length === 3);
  report('返回账目含 道具2 / 头像1', /道具 2 \/ 头像 1/.test(txt));
  console.log('     清场返回：' + txt);
})();

/* ---- ③ 开局自动清场倒计时 ---- */
(function testAutoClearGate() {
  E.cfg.autoClear = true; E.cfg.autoClearSec = 10;
  E._st.levelStartAt = Date.now() - 5000;
  report('开局 5s 时自动清场倒计时 ≈ 5s', E.status().autoClearIn === 5);
  E.cfg.autoClear = false;
})();

setTimeout(() => {
  console.log(bad ? '\n有 ' + bad + ' 项未通过' : '\n全部通过');
  process.exit(process.exitCode || 0);
}, 300);
