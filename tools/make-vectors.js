// Regenerates docs/test-vectors.json from rules.js. The Kotlin core tests replay the same file.
const fs = require("fs"), path = require("path"), R = require("../rules.js");
let s = 12345; const rnd = () => (s = (s * 1103515245 + 12345) & 0x7fffffff) / 0x80000000;
const out = { evaluate: [], standings: [] };
const seq = max => { const a = Array.from({ length: max }, (_, i) => i + 1); for (let i = max - 1; i > 0; i--) { const j = Math.floor(rnd() * (i + 1)); [a[i], a[j]] = [a[j], a[i]]; } return a; };
for (const p of R.PATTERNS) for (const max of R.MAXES) for (const f of [0, .3, .6, .85, 1]) {
  const card = R.newCard(max, rnd), drawn = seq(max).slice(0, Math.round(max * f));
  const e = R.evaluate(card, drawn, p.id);
  out.evaluate.push({ pattern: p.id, max, card, drawn, open: e.open, bingo: e.bingo, reach: e.reach, lineCells: e.lineCells, reachCells: e.reachCells });
}
for (let k = 0; k < 24; k++) {
  const rules = R.normRules({ pattern: R.PATTERNS[k % 9].id, cards: 1 + k % 4, max: R.MAXES[k % 3] });
  const drawn = seq(rules.max).slice(0, Math.round(rules.max * (.4 + .5 * rnd())));
  const players = Array.from({ length: 6 }, (_, i) => i === 5
    ? { pid: "old", name: "old", seq: 5, regAt: 0, legacy: { bingo: 1, reach: 2, at: 9 } }
    : { pid: "p" + i, name: "n" + i, seq: i, regAt: Math.floor(rnd() * drawn.length * .7), cards: Array.from({ length: rules.cards }, () => R.newCard(rules.max, rnd)) });
  const prizes = ["A", "B"];
  out.standings.push({ rules, drawn, players, prizes, expect: R.standings(players, drawn, rules, prizes) });
}
fs.writeFileSync(path.join(__dirname, "../docs/test-vectors.json"), JSON.stringify(out));
console.log(out.evaluate.length, out.standings.length);
