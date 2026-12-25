// When does a saved thing come back? The open FSRS-5 memory model (github.com/open-spaced-repetition), worked out
// again from the list of visits every time. So two phones that were both offline always agree after a sync.
// The same in Kotlin: android/app/src/main/kotlin/com/revisitly/app/core/Schedule.kt. Shared proofs: tests/vectors.
export const DAY = 86400000;
export const LATER = 0, GONE = 1, HAZY = 2, CLEAR = 3;
const W = [0.40255, 1.18385, 3.173, 15.69105, 7.1949, 0.5345, 1.4604, 0.0046, 1.54575, 0.1192, 1.01925, 1.9395, 0.11, 0.29605, 2.2698, 0.2315, 2.9898, 0.51655, 0.6621];
const WAITS = [1, 3, 7, 14, 30];                    // "not now", again and again: each time a longer rest
const clamp = (x, a, b) => Math.min(b, Math.max(a, x));
const firstHard = g => W[4] - Math.exp(W[5] * (g - 1)) + 1;

/** How likely it is still remembered after `days`, when its memory is `s` days strong. */
export const recall = (days, s) => Math.pow(1 + 19 / 81 * Math.max(0, days) / s, -0.5);

/** The same small number for the same text, on every device. */
export function hash(text) { let h = 2166136261; for (let i = 0; i < text.length; i++) { h ^= text.charCodeAt(i); h = Math.imul(h, 16777619); } return h >>> 0; }

/** How strong and how hard the memory is after one more answer. */
function after(s, d, visits, days, g) {
  if (!visits) return [W[g - 1], clamp(firstHard(g), 1, 10)];
  const r = recall(days, s); let n;
  if (days < .5) n = s * Math.exp(W[17] * (g - 3 + W[18]));
  else if (g === GONE) n = Math.min(s, W[11] * Math.pow(d, -W[12]) * (Math.pow(s + 1, W[13]) - 1) * Math.exp(W[14] * (1 - r)));
  else n = s * (1 + Math.exp(W[8]) * (11 - d) * Math.pow(s, -W[9]) * (Math.exp(W[10] * (1 - r)) - 1) * (g === HAZY ? W[15] : 1));
  return [clamp(n, .1, 3650), clamp(W[7] * firstHard(4) + (1 - W[7]) * (d - W[6] * (g - 3) * (10 - d) / 9), 1, 10)];
}
/** Whole days for a memory of that strength; not everything on the same day. */
function rest(id, visits, s) { const n = clamp(Math.round(s), 1, 365); return n > 3 ? n + Math.round(n * .08 * ((hash(id + visits) % 201) / 100 - 1)) : n; }

/** log: [[time, answer], ...] in any order. Gives { visits, slips, s, d, last, due, laters }. */
export function memory(id, saved, log) {
  let s = 0, d = 0, last = 0, visits = 0, slips = 0, laters = 0, due = saved + DAY;
  for (const [t, g] of [...log].sort((a, b) => a[0] - b[0] || a[1] - b[1])) {
    if (g === LATER) { due = t + WAITS[Math.min(laters++, WAITS.length - 1)] * DAY; continue; }
    // A better answer always flies at least a day farther than the one below it.
    const gap = (t - last) / DAY; let days = 0, now;
    for (let k = GONE; k <= g; k++) { now = after(s, d, visits, gap, k); days = Math.max(rest(id, visits + 1, now[0]), days + 1); }
    if (visits && g === GONE) slips++;
    [s, d] = now; visits++; laters = 0; last = t; due = t + days * DAY;
  }
  return { visits, slips, s, d, last, due, laters };
}

/** What each of the three answers would lead to, in days from `now`. */
export const ahead = (id, saved, log, now) => [GONE, HAZY, CLEAR].map(g => Math.round((memory(id, saved, [...log, [now, g]]).due - now) / DAY));

/** A day starts at four in the morning on the person's own clock. `zone`: minutes behind UTC, as getTimezoneOffset gives it. */
export const dayOf = (t, zone) => Math.floor((t - zone * 60000 - 4 * 3600000) / DAY);
