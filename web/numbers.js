// The page with the numbers. They are written down four times a day by .github/workflows/numbers.yml; this page only reads them.
const AT = 'https://raw.githubusercontent.com/vikramma27/revisitly/numbers/numbers.json', D = 864e5, iso = t => new Date(t).toISOString().slice(0, 10), next = (d, n = 1) => iso(Date.parse(d) + n * D);
const KINDS = [['android', 'phone', 'Phones'], ['web', 'browser', 'Browsers']];

/** What the sums say. `days` holds the sums at the beginning of a day, so a day is the difference to the day after. A day without a reading beside it stays empty instead of being guessed. */
export function figures(o) {
  const today = o.read.slice(0, 10), open = Object.keys(o.days).sort(), from = d => { const k = open.find(x => x >= d); return k ? o.days[k] : o.total; };
  const span = (key, a, b) => Object.fromEntries(KINDS.map(([p]) => [p, Math.max(0, (b ? from(b) : o.total)[p][key] - from(a)[p][key])]));
  const day = (key, d) => { const a = o.days[d], b = d === today ? o.total : o.days[next(d)]; return a && b ? Object.fromEntries(KINDS.map(([p]) => [p, b[p][key] - a[p][key]])) : null; };
  const wd = (new Date(today).getUTCDay() + 6) % 7, monday = next(today, -wd), first = today.slice(0, 8) + '01', before = iso(Date.parse(first) - D).slice(0, 8) + '01', had = d => open[0] < d;
  const list = []; for (let d = open[0] > next(today, -29) ? open[0] : next(today, -29); d <= today; d = next(d)) list.push({ d, active: day('day', d), fresh: day('new', d) });
  const all = key => Object.fromEntries(KINDS.map(([p]) => [p, o.total[p][key]]));
  return { today, apk: o.total.apk, fresh: all('new'), signed: all('signin'), day: span('day', today), week: span('week', monday), month: span('month', first), yesterday: had(today) ? day('day', next(today, -1)) : null, lastWeek: had(monday) ? span('week', next(monday, -7), monday) : null, lastMonth: had(first) ? span('month', before, first) : null, monthAt: first, beforeAt: before, list };
}
export const sum = x => x.android + x.web, num = n => n.toLocaleString('en-US'), many = (n, one) => `${num(n)} ${one}${n === 1 ? '' : 's'}`;
const month = d => new Date(d).toLocaleDateString('en-GB', { month: 'long', timeZone: 'UTC' }), short = d => new Date(d).toLocaleDateString('en-GB', { day: 'numeric', month: 'short', timeZone: 'UTC' });
/** Only what the numbers carry: nothing about zero, and "at least" where the counting is too low. */
export function sentences(f) {
  const full = f.lastMonth && sum(f.lastMonth) > sum(f.month) ? [f.lastMonth, f.beforeAt] : [f.month, f.monthAt];
  return [sum(f.fresh) && `Revisitly has been opened on at least ${many(sum(f.fresh), 'device')}.`, sum(full[0]) && `At least ${many(sum(full[0]), 'device')} used Revisitly in ${month(full[1])}.`, f.apk && `The Android app has been downloaded ${f.apk === 1 ? 'once' : num(f.apk) + ' times'}.`, sum(f.signed) && `At least ${many(sum(f.signed), 'device')} ${sum(f.signed) === 1 ? 'has' : 'have'} been signed in with Google.`].filter(Boolean);
}
/** The next round number above the highest column. */
export const top = m => { if (m <= 4) return 4; const p = 10 ** Math.floor(Math.log10(m)); return [1, 2, 4, 6, 8, 10].map(k => k * p).find(k => k >= m && k % 2 === 0) ?? 20 * p; };

const el = (tag, attr = {}, ...kids) => { const e = document.createElement(tag); for (const [k, v] of Object.entries(attr)) k === 'onclick' ? e.addEventListener('click', v) : e.setAttribute(k, v); e.append(...kids); return e; };
const svg = (tag, attr = {}, text) => { const e = document.createElementNS('http://www.w3.org/2000/svg', tag); for (const [k, v] of Object.entries(attr)) e.setAttribute(k, v); if (text != null) e.textContent = text; return e; };
const parts = x => `${many(x.android, 'phone')}, ${many(x.web, 'browser')}`;

function tiles(f) {
  const t = (name, n, ...more) => el('div', {}, el('dt', {}, name), el('dd', { class: 'big' }, num(n)), ...more.filter(Boolean).map(m => el('dd', { class: 'more' }, m)));
  return [t('Downloads of the Android app', f.apk, 'Updates from inside the app are not counted here'), t('Devices so far', sum(f.fresh), parts(f.fresh)), t('Signed in with Google', sum(f.signed), parts(f.signed)),
    t('Active today', sum(f.day), parts(f.day), f.yesterday && `Yesterday ${num(sum(f.yesterday))}`), t('Active this week', sum(f.week), parts(f.week), f.lastWeek && `Last week ${num(sum(f.lastWeek))}`), t('Active in ' + month(f.monthAt), sum(f.month), parts(f.month), f.lastMonth && `${month(f.beforeAt)} ${num(sum(f.lastMonth))}`)];
}
/** Columns by day, the browsers standing on the phones, with every number in a table below. */
function columns(box, list, key, what) {
  const have = list.filter(x => x[key]), table = el('details', {}, el('summary', {}, 'All of it as a table'), el('div', { class: 'rows', tabindex: 0, role: 'region', 'aria-label': what }, el('table', {}, el('thead', {}, el('tr', {}, ...['Day', 'Phones', 'Browsers', 'Together'].map(h => el('th', { scope: 'col' }, h)))), el('tbody', {}, ...list.toReversed().map(x => el('tr', {}, el('th', { scope: 'row' }, short(x.d)), ...(x[key] ? [x[key].android, x[key].web, sum(x[key])].map(n => el('td', {}, num(n))) : [el('td', { colspan: 3 }, 'not read')])))))));
  if (!have.some(x => sum(x[key]))) return box.replaceChildren(el('p', { class: 'empty' }, 'Nobody has been counted yet. The first columns appear here by themselves.'));
  const plot = el('div', { class: 'plot' }), tip = el('div', { class: 'tip', hidden: '' }), draw = () => {
    const W = box.clientWidth, H = 240, L = 46, B = 28, T = 10, max = top(Math.max(...have.map(x => sum(x[key])))), h = H - B - T, y = n => T + h - n / max * h, band = (W - L) / list.length, w = Math.min(24, Math.max(3, band - 4)), s = svg('svg', { role: 'group', 'aria-label': what });
    for (const n of [0, max / 2, max]) s.append(svg('line', { x1: L, x2: W, y1: y(n), y2: y(n) }), svg('text', { x: L - 10, y: y(n) + 5, 'text-anchor': 'end' }, num(n)));
    const each = Math.ceil(list.length / Math.max(2, Math.floor((W - L) / 90)));
    list.forEach((x, k) => { const g = svg('g'), X = L + k * band, mid = X + band / 2, v = x[key], back = list.length - 1 - k; if (back % each === 0) s.append(svg('text', { x: Math.min(mid, W - 22), y: H - 6, 'text-anchor': 'middle' }, short(x.d)));
      const hit = svg('rect', { class: 'hit', x: X, y: T, width: band, height: h, tabindex: 0, role: 'img', 'aria-label': `${short(x.d)}: ${v ? parts(v) : 'not read'}` }); g.append(hit); let up = 0;
      if (v) KINDS.forEach(([p, c], n) => { if (!v[p]) return; const last = n === 1 || !v.web, a = y(up) - (up ? 2 : 0); up += v[p]; const b = Math.min(y(up), a - 1), r = last ? Math.min(4, w / 2, a - b) : 0, l = mid - w / 2; g.append(svg('path', { class: c, 'pointer-events': 'none', d: `M${l} ${a}V${b + r}q0 ${-r} ${r} ${-r}h${w - 2 * r}q${r} 0 ${r} ${r}V${a}z` })); });
      const show = () => { tip.replaceChildren(el('span', {}, short(x.d) + (back ? '' : ', so far')), ...(v ? KINDS.map(([p, c, name]) => el('span', {}, el('i', { class: c }), el('b', {}, num(v[p])), ' ' + name.toLowerCase())) : [el('span', {}, 'not read')])); tip.hidden = false; tip.style.left = Math.max(0, Math.min(mid - tip.offsetWidth / 2, W - tip.offsetWidth)) + 'px'; }, hide = () => tip.hidden = true;
      g.addEventListener('pointerenter', show); g.addEventListener('pointerleave', hide); hit.addEventListener('focus', show); hit.addEventListener('blur', hide); s.append(g); });
    plot.replaceChildren(s, tip); };
  box.replaceChildren(el('div', { class: 'key' }, ...KINDS.map(([, c, name]) => el('span', {}, el('i', { class: c }), name))), plot, table); draw(); let wide = box.clientWidth; new ResizeObserver(() => { if (box.clientWidth !== wide) { wide = box.clientWidth; draw(); } }).observe(box);
}
export function show(o) {
  const f = figures(o), at = id => document.getElementById(id), lines = sentences(f);
  at('when').textContent = `As of ${new Date(o.read).toLocaleString('en-GB', { day: 'numeric', month: 'long', year: 'numeric', hour: '2-digit', minute: '2-digit' })}. Read again every six hours. Counted since ${short(o.since)} ${o.since.slice(0, 4)}.`;
  at('all').hidden = false; at('tiles').replaceChildren(...tiles(f)); columns(at('active'), f.list, 'active', 'Devices active each day'); columns(at('fresh'), f.list, 'fresh', 'New devices each day');
  at('lines').replaceChildren(...(lines.length ? lines.map(t => el('li', {}, el('span', {}, t), el('button', { class: 'btn', type: 'button', onclick: async e => { const b = e.currentTarget; let ok = true; try { await navigator.clipboard.writeText(t); } catch { ok = false; } b.firstChild.textContent = ok ? 'Copied' : 'Please mark it'; setTimeout(() => b.firstChild.textContent = 'Copy', 2000); } }, el('span', {}, 'Copy')))) : [el('li', { class: 'empty' }, 'As soon as somebody has been counted, sentences for your posts stand here.')]));
}
if (globalThis.document) fetch(AT, { cache: 'no-cache' }).then(r => { if (!r.ok) throw r.status; return r.json(); }).then(show).catch(() => { document.getElementById('when').textContent = 'The numbers cannot be fetched right now. Please try again in a few minutes.'; });
