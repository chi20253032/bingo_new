/* Bingo rules shared by every screen of the web version.
 * Must behave exactly like android/core Rules.kt; both are checked against docs/test-vectors.json. */
(function (root) {
  "use strict";
  const LETTERS = "BINGO";
  const LINES = (() => {
    const L = [];
    for (let i = 0; i < 5; i++) { L.push([0, 1, 2, 3, 4].map(j => i * 5 + j)); L.push([0, 1, 2, 3, 4].map(j => j * 5 + i)); }
    L.push([0, 6, 12, 18, 24]); L.push([4, 8, 12, 16, 20]);
    return L;
  })();
  const all = f => Array.from({ length: 25 }, (_, i) => i).filter(i => f(Math.floor(i / 5), i % 5));

  /** `lines`: number of completed lines needed. `mask`: cells that must all be open. */
  const PATTERNS = [
    { id: "line1", ja: "1列", en: "1 line", lines: 1 },
    { id: "line2", ja: "2列", en: "2 lines", lines: 2 },
    { id: "line3", ja: "3列", en: "3 lines", lines: 3 },
    { id: "corners", ja: "四隅", en: "Corners", mask: [0, 4, 20, 24] },
    { id: "x", ja: "バツ", en: "X", mask: all((r, c) => r === c || r + c === 4) },
    { id: "plus", ja: "十字", en: "Plus", mask: all((r, c) => r === 2 || c === 2) },
    { id: "heart", ja: "ハート", en: "Heart", mask: [1, 3, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 16, 17, 18, 22] },
    { id: "frame", ja: "外周", en: "Frame", mask: all((r, c) => r === 0 || r === 4 || c === 0 || c === 4) },
    { id: "full", ja: "全部", en: "Full house", mask: all(() => true) },
  ];
  const MAXES = [75, 50, 30];
  const MAX_CARDS = 4;
  const DEFAULT = Object.freeze({ pattern: "line1", cards: 1, max: 75 });

  const patternOf = id => PATTERNS.find(p => p.id === id) || PATTERNS[0];
  function normRules(r) {
    r = r || {};
    return {
      pattern: patternOf(r.pattern).id,
      cards: Math.min(MAX_CARDS, Math.max(1, r.cards | 0 || 1)),
      max: MAXES.includes(r.max) ? r.max : 75,
    };
  }
  const isStandard = r => r.pattern === "line1" && r.cards === 1 && r.max === 75;
  const letterOf = (n, max) => LETTERS[Math.floor((n - 1) / ((max || 75) / 5))];

  function newCard(max, rnd) {
    const w = (max || 75) / 5, rand = rnd || Math.random, cols = [];
    for (let c = 0; c < 5; c++) {
      const a = Array.from({ length: w }, (_, i) => c * w + i + 1);
      for (let i = a.length - 1; i > 0; i--) { const j = Math.floor(rand() * (i + 1)); [a[i], a[j]] = [a[j], a[i]]; }
      cols.push(a.slice(0, 5));
    }
    return Array.from({ length: 25 }, (_, i) => i === 12 ? 0 : cols[i % 5][Math.floor(i / 5)]);
  }
  function isValidCard(card, max) {
    if (!Array.isArray(card) || card.length !== 25 || card[12] !== 0) return false;
    const w = (max || 75) / 5, seen = new Set();
    return card.every((n, i) => {
      if (i === 12) return true;
      const c = i % 5;
      if (!Number.isInteger(n) || n <= c * w || n > (c + 1) * w || seen.has(n)) return false;
      seen.add(n); return true;
    });
  }

  function score(open, p) {
    if (p.mask) return p.mask.every(i => open[i]) ? 1 : 0;
    const k = LINES.filter(L => L.every(i => open[i])).length;
    return Math.max(0, k - p.lines + 1);
  }
  /** bingo: 0 = not yet. reachCells: closed cells that would raise the score if opened next. */
  function evaluate(card, drawn, patternId) {
    const p = patternOf(patternId), set = new Set(drawn);
    const open = card.map(n => n === 0 || set.has(n));
    const bingo = score(open, p), reachCells = [];
    for (let i = 0; i < 25; i++) {
      if (open[i]) continue;
      open[i] = true; if (score(open, p) > bingo) reachCells.push(i); open[i] = false;
    }
    const lineCells = new Set();
    if (p.mask) { if (bingo) p.mask.forEach(i => lineCells.add(i)); }
    else LINES.forEach(L => { if (L.every(i => open[i])) L.forEach(i => lineCells.add(i)); });
    const reach = p.id === "line1" ? LINES.filter(L => L.filter(i => open[i]).length === 4).length : reachCells.length;
    return { open, bingo, reach, lineCells: [...lineCells].sort((a, b) => a - b), reachCells };
  }

  /** How many numbers had been drawn when these cards first won, never earlier than when they were registered. */
  function winAt(cards, drawn, patternId, regAt) {
    for (let k = Math.max(0, regAt | 0); k <= drawn.length; k++) {
      const d = drawn.slice(0, k);
      if (cards.some(c => evaluate(c, d, patternId).bingo > 0)) return k;
    }
    return null;
  }

  /**
   * Host-side ranking. players: [{pid,name,seq,regAt,cards?,legacy?:{bingo,reach,at}}]
   * Players with registered cards are judged by the host. Old clients (no cards) are trusted only under standard rules.
   * Winners are ordered by winning draw, then by join order; prizes go out in that order.
   */
  function standings(players, drawn, rules, prizes) {
    const rows = players.map(p => {
      let bingo = 0, reach = 0, at = null;
      if (p.cards && p.cards.length) {
        p.cards.forEach(c => { const e = evaluate(c, drawn, rules.pattern); bingo += e.bingo; reach += e.reach; });
        at = bingo ? winAt(p.cards, drawn, rules.pattern, p.regAt) : null;
      } else if (p.legacy && isStandard(rules)) { bingo = p.legacy.bingo | 0; reach = p.legacy.reach | 0; at = bingo ? (p.legacy.at == null ? drawn.length : p.legacy.at) : null; }
      return { pid: p.pid, name: p.name, seq: p.seq, bingo, reach, at, rank: null, prize: null };
    });
    rows.sort((a, b) => (a.at == null ? 1 : 0) - (b.at == null ? 1 : 0) || (a.at || 0) - (b.at || 0) || (a.at == null ? b.reach - a.reach : 0) || a.seq - b.seq);
    rows.forEach((r, i) => { if (r.at != null) { r.rank = i + 1; r.prize = (prizes && prizes[i]) || null; } });
    return rows;
  }

  const api = { LETTERS, LINES, PATTERNS, MAXES, MAX_CARDS, DEFAULT, patternOf, normRules, isStandard, letterOf, newCard, isValidCard, evaluate, winAt, standings };
  if (typeof module !== "undefined" && module.exports) module.exports = api; else root.BingoRules = api;
})(typeof self !== "undefined" ? self : this);
