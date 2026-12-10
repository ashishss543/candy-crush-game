'use strict';
/* =====================================================================
   CANDY MATCH SAGA — Thin Frontend Client for Java Localhost Engine
   All game rules, board physics, matching, synthesis, AI opponent,
   worth evaluation, persistence, and analytics execute in Java.
   ===================================================================== */
const R = 8, C = 8;
const $ = s => document.querySelector(s);
const esc = s => String(s).replace(/[&<>"']/g, m => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[m]));
const sleep = ms => new Promise(r => setTimeout(r, ms));

let CFG = { sound: true, candies: {}, formulas: [], rules: [], icons: [], baseIds: [], levels: [] };
let S = null;            // Active session snapshot from Java server
let busy = false;
let sel = null;
let hint = null;
let pickedLevel = 1;
let selectedBook = null; // {type:'candy'|'formula'|'rule', id}
let bookTab = 'candies';
let runToken = 0;        // Cancels stale animations when restarting/leaving

/* ---------- HTTP API client ---------- */
async function api(url, opts = {}) {
  const fetchOpts = { method: opts.method || 'GET', headers: {} };
  if (opts.body !== undefined) {
    fetchOpts.headers['Content-Type'] = 'application/json';
    fetchOpts.body = JSON.stringify(opts.body);
  }
  const resp = await fetch(url, fetchOpts);
  const data = await resp.json();
  if (!resp.ok) {
    throw new Error(data && data.error ? data.error : `Server error (${resp.status})`);
  }
  return data;
}

/* ---------- Web Audio SFX ---------- */
let actx = null;
function tone(f, d = .12, type = 'sine', v = .06, delay = 0) {
  if (!CFG.sound) return;
  try {
    actx = actx || new (window.AudioContext || window.webkitAudioContext)();
    const o = actx.createOscillator(), g = actx.createGain(), t0 = actx.currentTime + delay;
    o.type = type; o.frequency.setValueAtTime(f, t0);
    g.gain.setValueAtTime(v, t0); g.gain.exponentialRampToValueAtTime(.0001, t0 + d);
    o.connect(g); g.connect(actx.destination); o.start(t0); o.stop(t0 + d);
  } catch (e) {}
}
const sfx = {
  swap: () => tone(330, .08, 'triangle'),
  bad: () => tone(160, .18, 'sawtooth', .04),
  match: n => { tone(440 + n * 70, .14, 'triangle'); tone(660 + n * 90, .16, 'sine', .05, .07); },
  synth: () => [523, 659, 784, 1047].forEach((f, i) => tone(f, .18, 'sine', .06, i * .07)),
  win: () => [523, 659, 784, 1047, 1319].forEach((f, i) => tone(f, .25, 'triangle', .07, i * .1)),
  lose: () => [392, 330, 262].forEach((f, i) => tone(f, .3, 'sawtooth', .04, i * .15))
};

/* ---------- Rendering ---------- */
const boardEl = $('#board');

function renderBoard(grid, o = {}) {
  if (!grid) return;
  const pop = new Set(o.pop || []), fall = o.fall, born = new Set(o.born || []), shake = new Set(o.shake || []);
  const frostHits = new Set(o.frostingHits || []);
  const jelly = o.jelly || (S ? S.jelly : null);
  const chutes = S && S.hasDropChutes;
  let h = '';
  for (let r = 0; r < R; r++) for (let c = 0; c < C; c++) {
    const x = grid[r][c], k = r * C + c;
    let inner = '';
    let isSynth = false;
    if (x) {
      if (x.t === 'frosting') {
        const hp = x.hp || 1;
        const cls = ['candy', 'frosting', 'frosting-' + Math.min(2, hp)];
        if (frostHits.has(k)) cls.push('frost-hit');
        if (shake.has(k)) cls.push('shake');
        inner = `<div class="${cls.join(' ')}" title="Sugar Frosting (${hp} layer${hp > 1 ? 's' : ''}) — match beside to break"></div>`;
      } else if (x.t === 'ing_cherry' || x.t === 'ing_nut') {
        const icon = x.t === 'ing_nut' ? '🌰' : '🍒';
        const label = x.t === 'ing_nut' ? 'Hazelnut' : 'Cherry';
        const cls = ['candy', 'ingredient'];
        if (pop.has(k)) cls.push('pop');
        else if (shake.has(k)) cls.push('shake');
        else if (fall && fall[r][c]) cls.push('fall');
        inner = `<div class="${cls.join(' ')}" title="${label} — bring to bottom row" style="${fall && fall[r][c] ? '--f:' + fall[r][c] : ''}">${icon}</div>`;
      } else {
        const cd = CFG.candies[x.t] || CFG.candies.red || { color: '#e8334a', icon: '🍓', base: true, name: 'Candy', pts: 30 };
        isSynth = !cd.base && x.t !== 'bomb';
        const cls = ['candy'];
        if (x.t === 'bomb') cls.push('bomb');
        if (isSynth) cls.push('synth');
        if (x.s) cls.push('s-' + x.s);
        if (pop.has(k)) cls.push('pop');
        else if (shake.has(k)) cls.push('shake');
        else if (born.has(k)) cls.push('born');
        else if (fall && fall[r][c]) cls.push('fall');
        const tip = `${cd.name}${isSynth ? ' ✦ Synthesized' : ''} (${cd.pts} pts)`;
        inner = `<div class="${cls.join(' ')}" title="${esc(tip)}" style="--cc:${cd.color};${fall && fall[r][c] ? '--f:' + fall[r][c] : ''}">${cd.icon}</div>`;
      }
      if (pop.has(k)) inner += '<span class="pop-ring"></span>';
    }
    const cc = ['cell'];
    if ((r + c) % 2) cc.push('alt');
    const jl = jelly && jelly[r] ? jelly[r][c] : 0;
    if (jl === 1) cc.push('jelly-1');
    else if (jl >= 2) cc.push('jelly-2');
    if (chutes && r === R - 1 && !jl) cc.push('exit-chute');
    if (isSynth) cc.push('synth-cell');
    if (sel && sel[0] === r && sel[1] === c) cc.push('sel');
    if (hint && hint.some(p => p[0] === r && p[1] === c)) cc.push('hint');
    h += `<div class="${cc.join(' ')}" data-r="${r}" data-c="${c}">${inner}</div>`;
  }
  boardEl.innerHTML = h;
}

function renderObjectives(tasks) {
  if (!S) return;
  const tagEl = $('#objTag'), titleEl = $('#objTitle'), listEl = $('#objList');
  if (tagEl) tagEl.textContent = S.levelModeTag || 'Mission';
  if (titleEl) titleEl.textContent = `Level ${S.level}: ${S.levelTitle || ''}`;
  if (!listEl) return;
  const items = tasks || S.tasks || [];
  listEl.innerHTML = items.map(t => {
    let visual = '';
    if (t.icon) visual = `<span class="oic">${t.icon}</span>`;
    else if (t.kind === 'JELLY') visual = '<span class="obj-swatch jelly"></span>';
    else if (t.kind === 'FROSTING') visual = '<span class="obj-swatch frost"></span>';
    else if (t.kind === 'MAKE_STRIPED') visual = '<span class="obj-swatch striped"></span>';
    let counter = '';
    if (t.done) counter = '<b>✓ Done</b>';
    else if (t.kind === 'JELLY' || t.kind === 'FROSTING') counter = `<span>${esc(t.label)}</span><b>${t.remaining} left</b>`;
    else if (t.kind === 'SCORE') counter = `<span>Score</span><b>${t.progress.toLocaleString()} / ${t.target.toLocaleString()}</b>`;
    else counter = `<span>${esc(t.label)}</span><b>${t.progress} / ${t.target}</b>`;
    return `<div class="obj-pill ${t.done ? 'done' : ''}">${visual}${counter}</div>`;
  }).join('');
}

function showBeams(beams) {
  for (const b of (beams || [])) {
    const el = document.createElement('div');
    el.className = 'beam ' + (b.dir === 'h' ? 'h' : 'v');
    const pct = ((b.index + 0.5) / R) * 100;
    if (b.dir === 'h') el.style.top = pct + '%';
    else el.style.left = pct + '%';
    boardEl.appendChild(el);
    setTimeout(() => el.remove(), 320);
  }
}

function showCallout(text) {
  if (!text) return;
  const el = document.createElement('div');
  el.className = 'callout';
  el.textContent = text;
  boardEl.appendChild(el);
  setTimeout(() => el.remove(), 1060);
}

function floatText(txt, r, c) {
  const cell = boardEl.querySelector(`.cell[data-r="${r}"][data-c="${c}"]`);
  if (!cell) return;
  const f = document.createElement('div');
  f.className = 'floaty';
  f.textContent = txt;
  cell.appendChild(f);
  setTimeout(() => f.remove(), 1000);
}

function applyHud(hud) {
  if (!S) return;
  const P = hud.player, A = hud.ai;
  $('#hName').textContent = S.name;
  $('#hLevel').textContent = S.level;
  $('#hScore').textContent = P.score.toLocaleString();
  $('#hTarget').textContent = S.target.toLocaleString();
  $('#hMoves').textContent = hud.movesLeft;
  $('#hMatches').textContent = P.matches;
  $('#sP').textContent = P.score.toLocaleString();
  $('#sA').textContent = A.score.toLocaleString();
  $('#mT').textContent = P.matches;
  if ($('#m2')) $('#m2').textContent = P.m['2'];
  $('#m3').textContent = P.m['3'];
  $('#m4').textContent = P.m['4'];
  $('#m5').textContent = P.m['5'];
  if (hud.aiPanel) {
    $('#aStrat').textContent = hud.aiPanel.strategy;
    $('#aFav').textContent = hud.aiPanel.favLabel;
    $('#aLvl').textContent = hud.aiPanel.levelLabel;
  }
  if (hud.tasks) renderObjectives(hud.tasks);
}

function updateHUD() {
  if (!S) return;
  applyHud({ movesLeft: S.movesLeft, player: S.player, ai: S.ai, aiPanel: S.aiPanel, tasks: S.tasks });
}

function setBanner(txt, cls = '') { const b = $('#banner'); b.textContent = txt; b.className = cls; }
function setSub(txt) { $('#subbar').textContent = txt; }

function addLog(msg) {
  const box = $('#log');
  const d = document.createElement('div');
  d.textContent = msg;
  box.prepend(d);
  while (box.children.length > 40) box.lastChild.remove();
}

function syncFullLog(entries) {
  const box = $('#log');
  box.innerHTML = '';
  for (const msg of (entries || [])) {
    const d = document.createElement('div');
    d.textContent = msg;
    box.appendChild(d);
  }
}

function toast(msg) {
  const t = document.createElement('div');
  t.className = 'toast';
  t.textContent = msg;
  document.body.appendChild(t);
  setTimeout(() => t.remove(), 2600);
}

/* ---------- Smooth Physical Swap Slide & Animation Playback ---------- */
function getCandyEl(r, c) {
  const cell = boardEl.querySelector(`.cell[data-r="${r}"][data-c="${c}"]`);
  return cell ? cell.querySelector('.candy') : null;
}

function animateSlideSwap(a, b) {
  const elA = getCandyEl(a[0], a[1]);
  const elB = getCandyEl(b[0], b[1]);
  if (!elA || !elB) return Promise.resolve();
  const dx = (b[1] - a[1]) * 100;
  const dy = (b[0] - a[0]) * 100;
  elA.classList.remove('grabbing', 'bounce-back');
  elB.classList.remove('grabbing', 'bounce-back');
  elA.classList.add('swapping-top');
  elB.classList.add('swapping');
  // Force reflow so browser interpolates smoothly from current drag offset to destination
  void elA.offsetWidth;
  elA.style.transform = `translate3d(${dx}%, ${dy}%, 0)`;
  elB.style.transform = `translate3d(${-dx}%, ${-dy}%, 0)`;
  return sleep(180);
}

function animateBounceBack(a, b) {
  const elA = getCandyEl(a[0], a[1]);
  const elB = getCandyEl(b[0], b[1]);
  if (!elA || !elB) return Promise.resolve();
  elA.classList.remove('swapping-top', 'swapping');
  elB.classList.remove('swapping-top', 'swapping');
  elA.classList.add('bounce-back');
  elB.classList.add('bounce-back');
  void elA.offsetWidth;
  elA.style.transform = 'translate3d(0, 0, 0)';
  elB.style.transform = 'translate3d(0, 0, 0)';
  return sleep(185);
}

async function replaySteps(steps, token) {
  for (const step of (steps || [])) {
    if (token !== runToken) return false;
    (step.logs || []).forEach(addLog);
    if (step.sfx === 'synth') sfx.synth();
    else sfx.match(step.combo || 1);
    renderBoard(step.popGrid, { pop: step.pop, frostingHits: step.frostingHits, jelly: step.jellyBefore });
    showBeams(step.beams);
    floatText(step.floatText, step.floatRow, step.floatCol);
    if (step.callout) showCallout(step.callout);
    if (step.hud) applyHud(step.hud);
    await sleep(275);
    if (token !== runToken) return false;

    let maxFall = 1;
    if (step.fall) {
      for (let r = 0; r < R; r++) for (let c = 0; c < C; c++) maxFall = Math.max(maxFall, step.fall[r][c] || 0);
    }
    renderBoard(step.afterGrid, { fall: step.fall, born: step.born, jelly: step.jellyAfter });
    await sleep(Math.min(460, 175 + maxFall * 44));
    if (token !== runToken) return false;
  }
  return true;
}

/* ---------- Exact Candy Crush Touch & Swipe Input ---------- */
let drag = null;

function isFrostingAt(r, c) {
  return !!(S && S.grid && S.grid[r] && S.grid[r][c] && S.grid[r][c].t === 'frosting');
}

function clearDragVisuals() {
  if (!drag) return;
  if (drag.el) {
    drag.el.classList.remove('grabbing');
    if (!drag.triggered) drag.el.style.transform = '';
  }
  if (drag.neighborEl && !drag.triggered) {
    drag.neighborEl.style.transform = '';
  }
}

boardEl.addEventListener('pointerdown', e => {
  if (!S || S.over || busy || S.turn !== 'player') return;
  const cell = e.target.closest('.cell');
  if (!cell) return;
  if (e.pointerType === 'touch') e.preventDefault();
  const r = +cell.dataset.r, c = +cell.dataset.c;
  if (isFrostingAt(r, c)) {
    const el = cell.querySelector('.candy');
    if (el) { el.classList.remove('shake'); void el.offsetWidth; el.classList.add('shake'); }
    sfx.bad();
    setSub('Frosting blocks cannot move. Make a match beside them to shatter them.');
    return;
  }
  const el = cell.querySelector('.candy');
  if (!el) return;
  try { boardEl.setPointerCapture(e.pointerId); } catch (_) {}
  el.classList.add('grabbing');
  drag = {
    id: e.pointerId,
    r, c,
    startX: e.clientX,
    startY: e.clientY,
    cellSize: Math.max(36, cell.getBoundingClientRect().width),
    el,
    neighborEl: null,
    triggered: false
  };
});

boardEl.addEventListener('pointermove', e => {
  if (!drag || drag.triggered || e.pointerId !== drag.id) return;
  if (!S || S.over || busy || S.turn !== 'player') return;
  const dx = e.clientX - drag.startX;
  const dy = e.clientY - drag.startY;
  const dist = Math.hypot(dx, dy);
  if (dist < 6) {
    drag.el.style.transform = 'scale(1.1)';
    if (drag.neighborEl) { drag.neighborEl.style.transform = ''; drag.neighborEl = null; }
    return;
  }

  let dr = 0, dc = 0;
  if (Math.abs(dx) >= Math.abs(dy)) dc = dx > 0 ? 1 : -1;
  else dr = dy > 0 ? 1 : -1;

  const nr = drag.r + dr, nc = drag.c + dc;
  const inBounds = nr >= 0 && nr < R && nc >= 0 && nc < C;
  const blocked = !inBounds || isFrostingAt(nr, nc);
  const travel = Math.abs(dr ? dy : dx);
  const threshold = Math.max(14, drag.cellSize * 0.28);

  if (blocked) {
    const resist = Math.min(travel * 0.18, drag.cellSize * 0.14);
    drag.el.style.transform = `translate3d(${dc * resist}px, ${dr * resist}px, 0) scale(1.06)`;
    if (drag.neighborEl) { drag.neighborEl.style.transform = ''; drag.neighborEl = null; }
    return;
  }

  const clamped = Math.min(travel, drag.cellSize * 0.45);
  drag.el.style.transform = `translate3d(${dc * clamped}px, ${dr * clamped}px, 0) scale(1.1)`;

  const nEl = getCandyEl(nr, nc);
  if (drag.neighborEl && drag.neighborEl !== nEl) drag.neighborEl.style.transform = '';
  drag.neighborEl = nEl;
  if (nEl) {
    nEl.style.transform = `translate3d(${-dc * clamped * 0.36}px, ${-dr * clamped * 0.36}px, 0)`;
  }

  // Trigger swap IMMEDIATELY when swipe crosses 30% of cell width (exact Candy Crush feel)
  if (travel >= threshold) {
    drag.triggered = true;
    const from = [drag.r, drag.c];
    const to = [nr, nc];
    try { boardEl.releasePointerCapture(e.pointerId); } catch (_) {}
    drag = null;
    playerMove(from, to);
  }
});

function finishPointer(e) {
  if (!drag || e.pointerId !== drag.id) return;
  const cur = drag;
  drag = null;
  try { boardEl.releasePointerCapture(e.pointerId); } catch (_) {}
  if (cur.el) {
    cur.el.classList.remove('grabbing');
    if (!cur.triggered) cur.el.style.transform = '';
  }
  if (cur.neighborEl && !cur.triggered) cur.neighborEl.style.transform = '';
  if (cur.triggered || !S || S.over || busy || S.turn !== 'player') return;

  // Fallback tap-to-select & tap-adjacent-to-swap
  const tapped = [cur.r, cur.c];
  const adj = (p, q) => Math.abs(p[0] - q[0]) + Math.abs(p[1] - q[1]) === 1;
  if (sel && adj(sel, tapped)) return playerMove(sel, tapped);
  sel = (sel && sel[0] === tapped[0] && sel[1] === tapped[1]) ? null : tapped;
  renderBoard(S.grid);
}

boardEl.addEventListener('pointerup', finishPointer);
boardEl.addEventListener('pointercancel', finishPointer);

async function playerMove(a, b) {
  if (!S || S.over || busy || S.turn !== 'player') return;
  const token = runToken;
  busy = true;
  sel = null;
  hint = null;

  try {
    sfx.swap();
    // Run smooth physical slide IN PARALLEL with Java backend validation!
    const [res] = await Promise.all([
      api('/api/game/swap', {
        method: 'POST',
        body: { sessionId: S.id, r1: a[0], c1: a[1], r2: b[0], c2: b[1] }
      }),
      animateSlideSwap(a, b)
    ]);
    if (token !== runToken) return;
    if (res.ignored) {
      S = res.session;
      renderBoard(S.grid);
      busy = false;
      return;
    }

    if (!res.valid) {
      await sleep(35);
      if (token !== runToken) return;
      sfx.bad();
      await animateBounceBack(a, b);
      if (token !== runToken) return;
      S = res.session;
      renderBoard(S.grid);
      if (res.subbar) setSub(res.subbar);
      updateHUD();
      busy = false;
      return;
    }

    const okReplay = await replaySteps(res.steps, token);
    if (!okReplay) return;

    if (res.levels) CFG.levels = res.levels;
    S = res.session;
    syncFullLog(S.log);
    updateHUD();

    if (res.targetToast) {
      sfx.win();
      toast(res.targetToast);
    }

    if (res.reshuffled) {
      toast('No moves left. Board reshuffled.');
      renderBoard(res.reshuffledGrid, { born: Array.from({ length: 64 }, (_, i) => i) });
      await sleep(400);
      if (token !== runToken) return;
    }

    if (res.targetReachedModal) {
      sfx.win();
      showTargetReachedModal(token);
      return;
    }

    if (res.endResult) {
      showEndModal(res.endResult);
      busy = false;
      return;
    }

    if (res.needsAiTurn) {
      await runAiTurn(token);
      return;
    }

    setBanner('Your Turn');
    setSub('Swipe any candy to swap, or click Show Hint.');
    renderBoard(S.grid);
    busy = false;
  } catch (err) {
    toast('Error: ' + err.message);
    if (S) renderBoard(S.grid);
    busy = false;
  }
}

async function runAiTurn(token) {
  setBanner("Opponent's Turn", 'ai');
  setSub('Opponent is choosing a move...');
  await sleep(600);
  if (token !== runToken) return;

  try {
    const preGrid = S.grid;
    const res = await api('/api/game/ai-turn', {
      method: 'POST',
      body: { sessionId: S.id }
    });
    if (token !== runToken) return;

    if (res.aiMove) {
      hint = res.aiMove;
      renderBoard(preGrid);
      await sleep(520);
      if (token !== runToken) return;
      hint = null;
      renderBoard(preGrid);
      if (res.swapLog) addLog(res.swapLog);
      sfx.swap();
      await animateSlideSwap(res.aiMove[0], res.aiMove[1]);
      if (token !== runToken) return;
      const okReplay = await replaySteps(res.steps, token);
      if (!okReplay) return;
      if (res.scoreLog) addLog(res.scoreLog);
    }

    if (res.reshuffled) {
      toast('No moves left. Board reshuffled.');
      renderBoard(res.reshuffledGrid || res.session.grid, { born: Array.from({ length: 64 }, (_, i) => i) });
      await sleep(400);
      if (token !== runToken) return;
    }

    if (res.levels) CFG.levels = res.levels;
    S = res.session;
    syncFullLog(S.log);
    updateHUD();
    renderBoard(S.grid);

    if (res.endResult) {
      showEndModal(res.endResult);
      busy = false;
      return;
    }

    setBanner('Your Turn');
    setSub('Swipe any candy to swap, or click Show Hint.');
    busy = false;
  } catch (err) {
    toast('Opponent error: ' + err.message);
    busy = false;
  }
}

function showTargetReachedModal(token) {
  openModal(`<div class="modal narrow res"><span class="badge">Mission Complete</span><h2>${esc(S.levelTitle || 'Level Complete!')}</h2>
    <p>${esc(S.name)} finished <b>${esc(S.levelSummary || 'the level')}</b> with <b>${S.player.score.toLocaleString()}</b> pts and <b>${S.movesLeft}</b> moves left.</p>
    <div class="actions" style="justify-content:center;margin-top:18px">
      ${S.level < 20 ? '<button class="btn go" id="rNext">Next Level</button>' : ''}
      <button class="btn" id="rKeep">Keep Playing</button>
    </div></div>`, () => {
    const n = $('#rNext');
    if (n) n.onclick = () => { closeModal(); busy = false; startGame(S.name, S.mode, S.level + 1); };
    $('#rKeep').onclick = async () => {
      closeModal();
      try {
        const res = await api('/api/game/keep-playing', { method: 'POST', body: { sessionId: S.id } });
        if (token !== runToken) return;
        S = res.session;
        updateHUD();
        renderBoard(S.grid);
        if (res.endResult) showEndModal(res.endResult);
        else {
          setBanner('Your Turn');
          setSub('Swap any two adjacent candies to match, or click Show Hint.');
        }
      } finally {
        busy = false;
      }
    };
  });
}

function showEndModal(r) {
  r.won ? sfx.win() : sfx.lose();
  setBanner('Level Over', 'over');
  setSub(r.title);
  openModal(`<div class="modal narrow res"><span class="badge ${r.won ? '' : 'lose'}">${r.won ? 'Victory' : 'Round Complete'}</span><h2>${esc(r.title)}</h2><p>${esc(r.msg)}</p>
    <p>Accuracy ${r.accuracy}% &middot; Max combo ${r.maxCombo}x</p>
    <div class="actions" style="justify-content:center;margin-top:18px">
      ${r.canNext ? '<button class="btn go" id="rNext">Next Level</button>' : ''}
      <button class="btn ${r.canNext ? '' : 'go'}" id="rAgain">Play Again</button>
      <button class="btn" id="rBI">View Stats</button>
    </div></div>`, () => {
    const n = $('#rNext');
    if (n) n.onclick = () => { closeModal(); startGame(S.name, S.mode, S.level + 1); };
    $('#rAgain').onclick = () => { closeModal(); startGame(S.name, S.mode, S.level); };
    $('#rBI').onclick = () => openDashboard();
  });
}

/* ---------- Hints ---------- */
$('#bHint').onclick = async () => {
  if (!S || S.over || busy || S.turn !== 'player') return;
  try {
    const res = await api('/api/game/hint', { method: 'POST', body: { sessionId: S.id } });
    if (!res.found) { toast(res.message || 'No valid moves.'); return; }
    S = res.session;
    hint = res.hint;
    renderBoard(S.grid);
    syncFullLog(S.log);
    setSub(res.subbar);
  } catch (e) {
    toast(e.message);
  }
};

/* ---------- Research Book & AI Worth Check ---------- */
const verdictHTML = v => `<div class="verdict ${v.ok ? 'ok' : 'no'}"><b>${v.ok ? 'Approved' : 'Rejected'}</b>${(v.reasons || []).map(esc).join('<br>')}</div>`;

function renderBook() {
  const q = $('#search').value.trim().toLowerCase();
  const el = $('#book');
  if (bookTab === 'candies') {
    const list = Object.values(CFG.candies).filter(c => !c.hidden && (!q || c.name.toLowerCase().includes(q)));
    el.innerHTML = `<div class="cgrid">${list.map(c =>
      `<button class="ccard ${!c.base ? 'synth' : ''} ${selectedBook && selectedBook.type === 'candy' && selectedBook.id === c.id ? 'on' : ''}" data-id="${esc(c.id)}"><span class="ic">${c.icon}</span>${esc(c.name)}<em>${c.pts} pts</em></button>`
    ).join('') || '<p>No candies match.</p>'}</div>`;
    el.querySelectorAll('.ccard').forEach(b => b.onclick = () => {
      selectedBook = { type: 'candy', id: b.dataset.id };
      renderBook();
      runWorth();
    });
  } else {
    const nm = i => CFG.candies[i] ? `${CFG.candies[i].icon} ${esc(CFG.candies[i].name)}` : '?';
    const std = [
      ['Match 3', 'Standard Match', 'Clears 3 identical candies in a line'],
      ['Match 4', 'Striped Candy', 'Creates a line-clearing candy'],
      ['Match 5', 'Color Bomb', 'Swap it to wipe one colour']
    ].map(x => ({ k: x[0], t: x[1], d: x[2] }));
    let h = `<span class="k">Match rules</span>` + std.filter(x => !q || (x.k + x.t).toLowerCase().includes(q))
      .map(x => `<div class="entry"><b>${x.k}</b> → ${x.t}<br>${x.d}</div>`).join('');
    const fs = CFG.formulas.filter(f => !q || (f.name + f.ing.map(i => CFG.candies[i] ? CFG.candies[i].name : '').join(' ')).toLowerCase().includes(q));
    h += `<span class="k" style="margin:8px 0 6px">Candy recipes</span>` + fs.map(f =>
      `<button class="entry ${selectedBook && selectedBook.type === 'formula' && selectedBook.id === f.id ? 'on' : ''}" data-t="formula" data-id="${esc(f.id)}">${f.ing.map(nm).join(' + ')} → <b>${f.icon} ${esc(f.name)}</b> (+${f.pts} pts)</button>`
    ).join('');
    const rs = CFG.rules.filter(r => !q || r.name.toLowerCase().includes(q));
    h += `<span class="k" style="margin:8px 0 6px">Bonus rules</span>` + rs.map(r =>
      `<button class="entry ${selectedBook && selectedBook.type === 'rule' && selectedBook.id === r.id ? 'on' : ''}" data-t="rule" data-id="${esc(r.id)}"><b>${esc(r.name)}</b><br>${esc(r.description || '')}</button>`
    ).join('');
    el.innerHTML = h;
    el.querySelectorAll('button.entry').forEach(b => b.onclick = () => {
      selectedBook = { type: b.dataset.t, id: b.dataset.id };
      renderBook();
      runWorth();
    });
  }
}

async function runWorth() {
  const box = $('#evalBox');
  if (!selectedBook) return;
  try {
    const res = await api('/api/worth/evaluate', {
      method: 'POST',
      body: { type: selectedBook.type, id: selectedBook.id }
    });
    box.innerHTML = `<h5>${esc(res.heading)}</h5><p>${esc(res.detail)}</p>${verdictHTML(res.verdict)}`;
  } catch (e) {
    box.innerHTML = '<p>The evaluator could not read this entry.</p>';
  }
}

$('#tabC').onclick = () => { bookTab = 'candies'; $('#tabC').classList.add('on'); $('#tabK').classList.remove('on'); renderBook(); };
$('#tabK').onclick = () => { bookTab = 'combos'; $('#tabK').classList.add('on'); $('#tabC').classList.remove('on'); renderBook(); };
$('#search').oninput = renderBook;
$('#bWorth').onclick = () => { if (!selectedBook) { toast('Pick a candy, formula or rule first.'); return; } runWorth(); };

/* ---------- Modals ---------- */
const ov = $('#ov');
function openModal(html, mount) { ov.innerHTML = html; ov.hidden = false; if (mount) mount(); }
function closeModal() { ov.hidden = true; ov.innerHTML = ''; }
ov.addEventListener('mousedown', e => { if (e.target === ov && !ov.querySelector('.res')) closeModal(); });
window.addEventListener('keydown', e => { if (e.key === 'Escape' && !ov.hidden && !ov.querySelector('.res')) closeModal(); });

function candyOptions(selectedId) {
  return Object.values(CFG.candies).filter(c => !c.hidden)
    .map(c => `<option value="${esc(c.id)}" ${selectedId === c.id ? 'selected' : ''}>${c.icon} ${esc(c.name)}</option>`).join('');
}

function openSynth() {
  openModal(`<div class="modal" role="dialog" aria-label="Create custom candy"><div class="mh"><h2>Create Custom Candy Recipe</h2><button class="x" id="mx" aria-label="Close">&times;</button></div>
    <div class="f"><label for="sN">Number of Ingredients:</label><select id="sN">
      <option value="3">3 Candies (Standard Recipe)</option>
      <option value="4">4 Candies (Rare Recipe)</option>
      <option value="5">5 Candies (Master Recipe)</option></select></div>
    <div class="f"><label>Ingredient Combination:</label><div class="ing" id="sIng"></div></div>
    <div class="f"><label for="sName">Candy Name:</label><input id="sName" maxlength="30" value="Sapphire Drop"></div>
    <div class="f"><label for="sIcon">Candy Icon (${CFG.icons.length} choices):</label><select id="sIcon">${CFG.icons.map(([i, n]) => `<option value="${i}" ${i === '💎' ? 'selected' : ''}>${i} ${esc(n)}</option>`).join('')}</select></div>
    <div class="f"><label for="sPts">Score Value:</label><input id="sPts" type="number" inputmode="numeric" value="140"></div>
    <div id="sOut"></div>
    <button class="btn warn" id="sCheck" style="margin-top:4px">Check Balance</button>
    <div class="actions"><button class="btn go" id="sAdd">Add Candy to Game</button><button class="btn ghost" id="sCancel">Cancel</button></div></div>`, () => {
    const ingBox = $('#sIng');
    const buildIng = () => {
      const n = +$('#sN').value;
      const prev = [...ingBox.querySelectorAll('select')].map(s => s.value);
      ingBox.innerHTML = Array.from({ length: n }, (_, i) =>
        (i ? '<span class="plus">+</span>' : '') +
        `<select aria-label="Ingredient ${i + 1}">${candyOptions(prev[i] || (i < 2 ? 'blue' : CFG.baseIds[i % 6]))}</select>`
      ).join('');
    };
    buildIng();
    $('#sN').onchange = buildIng;

    const readPayload = () => ({
      sessionId: S ? S.id : null,
      name: $('#sName').value,
      icon: $('#sIcon').value,
      ing: [...ingBox.querySelectorAll('select')].map(s => s.value),
      pts: $('#sPts').value === '' ? null : parseInt($('#sPts').value, 10)
    });

    $('#sCheck').onclick = async () => {
      try {
        const res = await api('/api/formulas/check', { method: 'POST', body: readPayload() });
        $('#sOut').innerHTML = verdictHTML(res.verdict);
      } catch (e) {
        $('#sOut').innerHTML = `<div class="verdict no"><b>Error</b>${esc(e.message)}</div>`;
      }
    };

    $('#sAdd').onclick = async () => {
      try {
        const res = await api('/api/formulas', { method: 'POST', body: readPayload() });
        $('#sOut').innerHTML = verdictHTML(res.verdict);
        if (!res.ok) return;
        CFG = res.config;
        if (res.session) { S = res.session; syncFullLog(S.log); }
        renderBook();
        toast(`${res.formula.icon} ${res.formula.name} added to the game.`);
        closeModal();
      } catch (e) {
        $('#sOut').innerHTML = `<div class="verdict no"><b>Could not add candy</b>${esc(e.message)}</div>`;
      }
    };
    $('#mx').onclick = $('#sCancel').onclick = closeModal;
  });
}

function openRule() {
  openModal(`<div class="modal" role="dialog" aria-label="Create bonus rule"><div class="mh"><h2>Create Bonus Rule</h2><button class="x" id="mx" aria-label="Close">&times;</button></div>
    <div class="f"><label for="rName">Rule Name:</label><input id="rName" maxlength="40" value="Grape Triple Bonus"></div>
    <div class="f"><label for="rKind">When this happens:</label><select id="rKind">
      <option value="match">A match is made</option><option value="synth">A candy is crafted</option><option value="combo">A cascade reaches a combo level</option></select></div>
    <div class="f" id="rCandyBox"><label for="rCandy">Candy involved:</label><select id="rCandy"><option value="">Any candy</option>${candyOptions('purple')}</select></div>
    <div class="f" id="rNBox"><label for="rN">Match size or combo level (3 to 5):</label><select id="rN"><option>3</option><option>4</option><option>5</option></select></div>
    <div class="f"><label for="rRew">Reward:</label><select id="rRew"><option value="points">Bonus points</option><option value="moves">Extra moves</option></select></div>
    <div class="f"><label for="rVal">Reward amount:</label><input id="rVal" type="number" inputmode="numeric" value="100"></div>
    <div id="rOut"></div>
    <button class="btn warn" id="rCheck" style="margin-top:4px">Check Balance</button>
    <div class="actions"><button class="btn go" id="rAdd">Add Rule to Game</button><button class="btn ghost" id="rCancel">Cancel</button></div></div>`, () => {
    const sync = () => {
      const k = $('#rKind').value;
      $('#rCandyBox').hidden = k === 'combo';
      $('#rNBox').hidden = k === 'synth';
    };
    $('#rKind').onchange = sync;
    sync();

    const readPayload = () => ({
      sessionId: S ? S.id : null,
      name: $('#rName').value.trim(),
      trigKind: $('#rKind').value,
      trigCandy: $('#rCandy').value || null,
      trigN: +$('#rN').value,
      rewKind: $('#rRew').value,
      rewVal: $('#rVal').value === '' ? null : parseInt($('#rVal').value, 10)
    });

    $('#rCheck').onclick = async () => {
      try {
        const res = await api('/api/rules/check', { method: 'POST', body: readPayload() });
        $('#rOut').innerHTML = verdictHTML(res.verdict);
      } catch (e) {
        $('#rOut').innerHTML = `<div class="verdict no"><b>Error</b>${esc(e.message)}</div>`;
      }
    };

    $('#rAdd').onclick = async () => {
      try {
        const res = await api('/api/rules', { method: 'POST', body: readPayload() });
        $('#rOut').innerHTML = verdictHTML(res.verdict);
        if (!res.ok) return;
        CFG = res.config;
        if (res.session) { S = res.session; syncFullLog(S.log); }
        renderBook();
        toast(`Rule “${res.rule.name}” added.`);
        closeModal();
      } catch (e) {
        $('#rOut').innerHTML = `<div class="verdict no"><b>Could not add rule</b>${esc(e.message)}</div>`;
      }
    };
    $('#mx').onclick = $('#rCancel').onclick = closeModal;
  });
}

$('#bSynth').onclick = openSynth;
$('#bRule').onclick = openRule;

/* ---------- Analytics & Exports ---------- */
async function openDashboard() {
  if (!S) return;
  try {
    const d = await api(`/api/dashboard?sessionId=${encodeURIComponent(S.id)}`);
    const P = d.player, A = d.ai;
    const m3 = P.m['3'], m4 = P.m['4'], m5 = P.m['5'];
    const tot = m3 + m4 + m5, mx = Math.max(1, m3, m4, m5);
    const bar = (l, v) => `<div class="bar"><span>${l}</span><i><u style="width:${Math.round(v * 100 / mx)}%"></u></i><b>${v}</b></div>`;
    openModal(`<div class="modal" role="dialog" aria-label="Match statistics"><div class="mh"><h2>Match Statistics &amp; Telemetry</h2><button class="x" id="mx" aria-label="Close">&times;</button></div>
      <div class="tiles">
        <div class="tile"><small>Player vs Opponent</small><b>${P.score.toLocaleString()} / ${A.score.toLocaleString()}</b></div>
        <div class="tile"><small>Moves Played</small><b>${P.moves} / ${A.moves}</b></div>
        <div class="tile"><small>Swap Accuracy</small><b style="color:var(--white)">${P.accuracy}%</b></div>
        <div class="tile"><small>Match 3 / 4 / 5</small><b>${m3} / ${m4} / ${m5}</b></div>
        <div class="tile"><small>Max Combo</small><b style="color:var(--white)">${P.maxCombo}x</b></div></div>
      <div class="dash2">
        <div class="box"><h3>Match Breakdown</h3>${bar('Match 3 (Standard)', m3)}${bar('Match 4 (Striped)', m4)}${bar('Match 5 (Bomb)', m5)}<small style="color:var(--mute)">${tot} matches in total</small></div>
        <div class="box"><h3>Swap Precision</h3><div class="meter"><u style="width:${P.accuracy}%"></u></div>
          <span style="color:var(--white);font-weight:700">Accuracy: ${P.accuracy}% (${P.valid} valid, ${P.invalid} invalid)</span>
          <p style="color:var(--mute);margin:10px 0 0;font-size:.82rem">Target progress: ${d.targetProgress}% (${P.score.toLocaleString()} of ${d.target.toLocaleString()}). Hints used: ${d.hints}.</p></div></div>
      <h3 style="color:var(--ink);margin:0 0 8px;font-size:.96rem">Recent Sessions (player_game_data.csv)</h3>
      <div class="tbl"><table><thead><tr><th>PlayerID</th><th>SessionID</th><th>Mode</th><th>Level</th><th>Player Score</th><th>Opponent</th><th>Valid Swaps</th><th>Matches</th><th>Combo</th><th>Status</th></tr></thead><tbody>
      ${d.rows.map(r => `<tr><td>${esc(r.PlayerID)}</td><td>${esc(r.SessionID)}</td><td>${esc(r.Mode)}</td><td>${r.Level}</td><td>${r.PlayerScore}</td><td>${r.AIScore}</td><td>${r.ValidSwaps}</td><td>${r.Matches}</td><td>${esc(r.Combo)}</td><td>${esc(r.Status)}</td></tr>`).join('')}
      </tbody></table></div>
      <div class="actions"><button class="btn go" id="dCsv">Export CSV</button><button class="btn" id="dJson">Export JSON</button><button class="btn ghost" id="dClose">Close</button></div></div>`, () => {
      $('#mx').onclick = $('#dClose').onclick = closeModal;
      $('#dCsv').onclick = () => doExport('csv');
      $('#dJson').onclick = () => doExport('json');
    });
  } catch (e) {
    toast(e.message);
  }
}

async function doExport(fmt) {
  try {
    const sid = S ? `?sessionId=${encodeURIComponent(S.id)}` : '';
    const data = await api(`/api/export/${fmt}${sid}`);
    // Trigger browser download from Java endpoint
    const a = document.createElement('a');
    a.href = `/api/export/${fmt}${sid ? sid + '&' : '?'}download=1`;
    a.download = data.filename;
    document.body.appendChild(a);
    a.click();
    a.remove();

    openModal(`<div class="modal narrow" role="dialog" aria-label="Export data"><div class="mh"><h2>Export ${esc(data.filename)}</h2><button class="x" id="mx" aria-label="Close">&times;</button></div>
      <p style="margin:0 0 10px;color:var(--mute);font-size:.84rem">${data.rowCount} session row${data.rowCount > 1 ? 's' : ''}. Ready to open in Excel or import into Power BI.</p>
      <textarea class="out" id="xOut" readonly></textarea>
      <div class="actions"><button class="btn go" id="xCopy">Copy to clipboard</button><button class="btn ghost" id="xClose">Close</button></div></div>`, () => {
      $('#xOut').value = data.content;
      $('#mx').onclick = $('#xClose').onclick = closeModal;
      $('#xCopy').onclick = async () => {
        try { await navigator.clipboard.writeText(data.content); toast('Copied.'); }
        catch (e) { $('#xOut').select(); toast('Press Ctrl+C to copy the selected text.'); }
      };
    });
  } catch (e) {
    toast(e.message);
  }
}

$('#bBI').onclick = openDashboard;
$('#bCsv').onclick = () => doExport('csv');
$('#bJson').onclick = () => doExport('json');

/* ---------- Setup, Levels, Start / Restart / Home ---------- */
async function openLevels() {
  try {
    const res = await api('/api/levels');
    CFG.levels = res.levels;
  } catch (e) {}
  openModal(`<div class="modal narrow" style="width:min(760px,100%)" role="dialog" aria-label="Select level"><div class="mh"><h2>Choose a Level (20 Unique Missions)</h2><button class="x" id="mx" aria-label="Close">&times;</button></div>
    <div class="lvgrid">${CFG.levels.map(c =>
      `<button class="lv ${c.level === pickedLevel ? 'on' : ''}" data-n="${c.level}"><span class="st">${c.stars ? '★'.repeat(c.stars) : '&nbsp;'}</span><span class="mtag">${esc(c.modeTag || 'Score')}</span>Level ${c.level}<small>${esc(c.summary || (c.target.toLocaleString() + ' pts'))}<br>${c.moves} moves</small></button>`
    ).join('')}</div></div>`, () => {
    $('#mx').onclick = closeModal;
    ov.querySelectorAll('.lv').forEach(b => b.onclick = () => {
      pickedLevel = +b.dataset.n;
      const lvObj = CFG.levels.find(x => x.level === pickedLevel);
      $('#lvBtn').textContent = lvObj ? `Level ${pickedLevel}: ${lvObj.title} (${lvObj.modeTag})` : `Select Level (1–20): Level ${pickedLevel}`;
      closeModal();
    });
  });
}

$('#lvBtn').onclick = openLevels;
$('#sndBtn').onclick = async () => {
  try {
    const res = await api('/api/sound', { method: 'POST', body: { enabled: !CFG.sound } });
    CFG.sound = res.sound;
    $('#sndBtn').textContent = CFG.sound ? 'Sound: On' : 'Sound: Off';
    if (CFG.sound) tone(520, .1);
  } catch (e) {
    toast(e.message);
  }
};

async function startGame(name, mode, level) {
  runToken++;
  busy = false;
  sel = null;
  hint = null;
  try {
    const res = await api('/api/game/start', {
      method: 'POST',
      body: { name, mode, level, prevSessionId: S ? S.id : null }
    });
    CFG = res.config;
    S = res.session;
    $('#setup').hidden = true;
    $('#game').hidden = false;
    setBanner('Your Turn');
    setSub('Swipe any candy to swap, or click Show Hint.');
    syncFullLog(S.log);
    renderBoard(S.grid, { born: Array.from({ length: 64 }, (_, i) => i) });
    updateHUD();
    renderObjectives(S.tasks);
    renderBook();
    window.scrollTo(0, 0);
  } catch (e) {
    toast('Could not start the game: ' + e.message);
  }
}

$('#startBtn').onclick = () => {
  const mode = document.querySelector('input[name=mode]:checked').value;
  startGame($('#pname').value, mode, pickedLevel);
};

$('#bRestart').onclick = () => { if (S) startGame(S.name, S.mode, S.level); };

$('#bHome').onclick = async () => {
  runToken++;
  busy = false;
  if (S) {
    try { await api('/api/game/abandon', { method: 'POST', body: { sessionId: S.id } }); } catch (e) {}
  }
  $('#game').hidden = true;
  $('#setup').hidden = false;
  closeModal();
  loadCommunity();
};

/* ---------- Players Leaderboard (80 Tamil & Telugu Players) & Rate Us ---------- */
let COMM = null;

function starsText(n) {
  const full = Math.max(0, Math.min(5, Math.round(n)));
  return '★'.repeat(full) + '☆'.repeat(5 - full);
}

function buildCommunityMarkup(prefix) {
  return `
    <div class="comm-card">
      <div class="comm-head">
        <h2>Players Leaderboard</h2>
        <span class="comm-badge" id="${prefix}PCount">80 Players</span>
      </div>
      <div class="lb-controls">
        <input class="search" id="${prefix}Search" placeholder="Search 80 players..." aria-label="Search players">
        <div class="lb-filters">
          <button class="lb-fbtn on" data-f="all">All</button>
          <button class="lb-fbtn" data-f="top20">Top 20</button>
          <button class="lb-fbtn" data-f="lv15">Lv 15+</button>
        </div>
      </div>
      <div class="lb-scroll">
        <table class="lb-tbl">
          <thead><tr><th>Rank</th><th>Player</th><th>Level</th><th>Mode</th><th>Score</th></tr></thead>
          <tbody id="${prefix}Body"></tbody>
        </table>
      </div>
      <div class="lb-foot"><span id="${prefix}Foot">Loading players...</span><span>Sorted by highest score</span></div>
    </div>

    <div class="comm-card">
      <div class="comm-head">
        <h2>Rate Us &amp; Player Ratings</h2>
        <span class="comm-badge" id="${prefix}RBadge">4.6 ★</span>
      </div>
      <div class="rate-summary" id="${prefix}Summary"></div>
      <div class="rate-form">
        <div class="rate-form-top">
          <span>Rate your experience</span>
          <div class="star-picker" id="${prefix}Picker" role="radiogroup" aria-label="Select star rating">
            ${[1, 2, 3, 4, 5].map(n => `<button type="button" class="star-btn lit" data-v="${n}" aria-label="${n} stars">★</button>`).join('')}
          </div>
        </div>
        <div class="rate-row">
          <input id="${prefix}RName" maxlength="28" placeholder="Your name">
          <input id="${prefix}RComment" maxlength="240" placeholder="Write a short review (optional)...">
        </div>
        <button class="btn go" id="${prefix}RSubmit">Submit Rating</button>
      </div>
      <div class="rev-list" id="${prefix}Reviews"></div>
    </div>`;
}

function mountCommunityWidget(container, prefix) {
  if (!container || !COMM) return;
  container.innerHTML = buildCommunityMarkup(prefix);

  let filter = 'all';
  let chosenStars = 5;

  const searchEl = container.querySelector('#' + prefix + 'Search');
  const bodyEl = container.querySelector('#' + prefix + 'Body');
  const footEl = container.querySelector('#' + prefix + 'Foot');
  const pCountEl = container.querySelector('#' + prefix + 'PCount');
  const rBadgeEl = container.querySelector('#' + prefix + 'RBadge');
  const sumEl = container.querySelector('#' + prefix + 'Summary');
  const revEl = container.querySelector('#' + prefix + 'Reviews');
  const pickerEl = container.querySelector('#' + prefix + 'Picker');
  const rNameEl = container.querySelector('#' + prefix + 'RName');
  const rCommentEl = container.querySelector('#' + prefix + 'RComment');
  const rSubmitEl = container.querySelector('#' + prefix + 'RSubmit');

  const defaultName = (S && S.name) || ($('#pname') && $('#pname').value.trim()) || 'Player1';
  rNameEl.value = defaultName;

  function paintStars(v) {
    pickerEl.querySelectorAll('.star-btn').forEach(btn => {
      btn.classList.toggle('lit', +btn.dataset.v <= v);
    });
  }
  paintStars(chosenStars);
  pickerEl.querySelectorAll('.star-btn').forEach(btn => {
    btn.onmouseenter = () => paintStars(+btn.dataset.v);
    btn.onmouseleave = () => paintStars(chosenStars);
    btn.onclick = () => { chosenStars = +btn.dataset.v; paintStars(chosenStars); };
  });

  function renderPlayers() {
    const q = (searchEl.value || '').trim().toLowerCase();
    let list = COMM.players || [];
    if (filter === 'top20') list = list.slice(0, 20);
    else if (filter === 'lv15') list = list.filter(p => p.level >= 15);
    if (q) list = list.filter(p => p.name.toLowerCase().includes(q) || String(p.level).includes(q));

    pCountEl.textContent = `${COMM.totalPlayers.toLocaleString()} Players`;
    footEl.textContent = `Showing ${list.length.toLocaleString()} of ${COMM.totalPlayers.toLocaleString()} players`;
    bodyEl.innerHTML = list.map(p => {
      const rkCls = p.rank === 1 ? 'rk top1' : p.rank === 2 ? 'rk top2' : p.rank === 3 ? 'rk top3' : 'rk';
      return `<tr class="${p.live ? 'live-row' : ''}">
        <td><span class="${rkCls}">#${p.rank}</span></td>
        <td class="pname-cell">${esc(p.name)}${p.live ? '<span class="live-tag">LIVE</span>' : ''}</td>
        <td>Lv ${p.level}</td>
        <td>${esc(p.mode)}</td>
        <td><b>${Number(p.score).toLocaleString()}</b></td>
      </tr>`;
    }).join('') || '<tr><td colspan="5" style="text-align:center;padding:16px">No matching players found.</td></tr>';
  }

  function renderRatings() {
    const sm = COMM.ratingsSummary || { average: 4.6, total: 0, breakdown: {} };
    const total = Math.max(1, sm.total);
    rBadgeEl.textContent = `${sm.average.toFixed(1)} ★ (${sm.total})`;
    sumEl.innerHTML = `
      <div class="rate-big">
        <strong>${sm.average.toFixed(1)}</strong>
        <div class="stars-static">${starsText(sm.average)}</div>
        <small>${sm.total.toLocaleString()} ratings</small>
      </div>
      <div class="rate-bars">
        ${[5, 4, 3, 2, 1].map(s => {
          const cnt = (sm.breakdown && sm.breakdown[String(s)]) || 0;
          const pct = Math.round((cnt * 100) / total);
          return `<div class="rbar"><span>${s}★</span><i><u style="width:${pct}%"></u></i><b>${cnt}</b></div>`;
        }).join('')}
      </div>`;

    revEl.innerHTML = (COMM.ratings || []).map(r => `
      <div class="rev-item ${r.live ? 'live' : ''}">
        <div class="rev-top">
          <strong>${esc(r.name)}${r.live ? '<span class="live-tag">NEW</span>' : ''}</strong>
          <span class="rev-stars" aria-label="${r.stars} out of 5 stars">${starsText(r.stars)}</span>
        </div>
        <p class="rev-text">${esc(r.comment)}</p>
        <div class="rev-date">${esc(r.date || '')}</div>
      </div>`).join('');
  }

  container.querySelectorAll('.lb-fbtn').forEach(btn => {
    btn.onclick = () => {
      filter = btn.dataset.f;
      container.querySelectorAll('.lb-fbtn').forEach(x => x.classList.toggle('on', x === btn));
      renderPlayers();
    };
  });
  searchEl.oninput = renderPlayers;

  rSubmitEl.onclick = async () => {
    try {
      rSubmitEl.disabled = true;
      const res = await api('/api/ratings', {
        method: 'POST',
        body: { name: rNameEl.value.trim() || defaultName, stars: chosenStars, comment: rCommentEl.value.trim() }
      });
      COMM.ratingsSummary = res.ratingsSummary;
      COMM.ratings = res.ratings;
      rCommentEl.value = '';
      renderRatings();
      // Keep home screen ratings synced if submitted from modal
      const homeEl = $('#homeCommunity');
      if (homeEl && homeEl !== container) mountCommunityWidget(homeEl, 'hm');
      toast(`Thank you for your ${chosenStars}-star rating!`);
    } catch (e) {
      toast('Could not submit rating: ' + e.message);
    } finally {
      rSubmitEl.disabled = false;
    }
  };

  renderPlayers();
  renderRatings();
}

async function loadCommunity() {
  try {
    COMM = await api('/api/community');
    const homeEl = $('#homeCommunity');
    if (homeEl) mountCommunityWidget(homeEl, 'hm');
  } catch (e) {
    const homeEl = $('#homeCommunity');
    if (homeEl) homeEl.innerHTML = '';
  }
}

async function openCommunityModal() {
  try {
    COMM = await api('/api/community');
    openModal(`<div class="modal wide" role="dialog" aria-label="Players leaderboard and ratings">
      <div class="mh"><h2>Players Leaderboard &amp; Ratings</h2><button class="x" id="mx" aria-label="Close">&times;</button></div>
      <div class="community-grid" id="modalCommunity"></div>
    </div>`, () => {
      $('#mx').onclick = closeModal;
      mountCommunityWidget($('#modalCommunity'), 'md');
    });
  } catch (e) {
    toast(e.message);
  }
}

const bCommBtn = $('#bComm');
if (bCommBtn) bCommBtn.onclick = openCommunityModal;

/* ---------- Liquid Glass Specular Glare (Setup & Community Glass Cards) ---------- */
document.addEventListener('pointermove', e => {
  const card = e.target && e.target.closest ? e.target.closest('.setup-card, .comm-card') : null;
  if (!card) return;
  const r = card.getBoundingClientRect();
  card.style.setProperty('--mx', (((e.clientX - r.left) / r.width) * 100).toFixed(1) + '%');
  card.style.setProperty('--my', (((e.clientY - r.top) / r.height) * 100).toFixed(1) + '%');
});

/* ---------- Boot ---------- */
(async function boot() {
  try {
    CFG = await api('/api/config');
    $('#sndBtn').textContent = CFG.sound ? 'Sound: On' : 'Sound: Off';
    loadCommunity();
  } catch (e) {
    toast('Failed to connect to server: ' + e.message);
  }
})();
