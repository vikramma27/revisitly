// What lies over a page (a sheet, a round, a reader) has a step of its own in the browser's history: the phone's Back button closes it and leaves the page as it is.
const over = []; let pops = 0, after = [], planned = false, page = null, late = 0;
const have = () => history.state?.layer ?? 0;
function settle() {
  planned = false; if (pops) return; const n = over.length, h = have();
  if (h > n) { pops = 1; clearTimeout(late); late = setTimeout(() => { pops = 0; settle(); }, 600); history.go(n - h); return; }
  for (let k = h + 1; k <= n; k++) history.pushState({ ...history.state, layer: k }, '');
  const f = after; after = []; f.forEach(x => x());
}
const soon = () => { if (!planned) { planned = true; queueMicrotask(settle); } };
/** Something lies over the page now. `leave` puts it away; it is called when somebody presses Back. Gives what to call when it is gone. */
export function layer(leave) { const me = { leave }; over.push(me); soon(); return () => { const k = over.indexOf(me); if (k >= 0) { over.splice(k, 1); soon(); } }; }
/** There are steps left over from what was closed; `then` waits until they are gone. */
export const spent = () => pops > 0 || have() > over.length;
export const then = f => { after.push(f); soon(); };
/** The page that is shown, by its address. */
export const at = hash => { page = hash; };
/** The browser went a step: true when the page stays as it is. */
export function popped() {
  const own = pops > 0, moved = location.hash !== page; pops = 0; clearTimeout(late);
  if (!own && !moved) while (over.length > have()) { const l = over.at(-1); l.leave(); if (over.at(-1) === l) over.pop(); }
  if (own || have() > over.length) soon(); return !moved;
}
