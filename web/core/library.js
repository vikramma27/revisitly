// The library: topics and the things in them. Everything is kept on the device; two copies can always be joined.
import { memory, recall, dayOf, DAY, LATER, hash } from './schedule.js';

export const FIELDS = ['topic', 'kind', 'title', 'url', 'note', 'ask', 'answer', 'gist', 'tags', 'returnAt', 'still', 'opened', 'del', 'file', 'by', 'mins', 'text'];
export const TOPIC_FIELDS = ['name', 'paper', 'del', 'until'];
const PRECIOUS = ['title', 'note', 'ask', 'answer'];   // words of the person: the losing side is kept too
export const empty = () => ({ v: 2, topics: {}, items: {} });
export const newId = (now = Date.now()) => now.toString(36) + '-' + Array.from(crypto.getRandomValues(new Uint8Array(6)), b => (b % 36).toString(36)).join('');

export function makeItem(o, now = Date.now()) { return { id: o.id ?? newId(now), at: o.at ?? now, topic: '', kind: 'link', title: '', url: '', note: '', ask: '', answer: '', gist: '', tags: [], returnAt: 0, still: false, opened: 0, del: 0, file: '', by: '', mins: 0, text: '', marks: [], log: [], older: [], t: {}, ...o }; }
export function makeTopic(name, paper, now = Date.now(), id = newId(now)) { return { id, at: now, name, paper, del: 0, until: 0, t: {} }; }

/** Changes fields and notes when each was changed. */
export function change(thing, patch, now = Date.now()) {
  const t = { ...thing.t }, next = { ...thing };
  for (const [k, v] of Object.entries(patch)) if (JSON.stringify(thing[k]) !== JSON.stringify(v)) { next[k] = v; t[k] = Math.max(now, (thing.t[k] ?? thing.at) + 1); }
  next.t = t; return next;
}

const when = (x, f) => x.t?.[f] ?? x.at;
/** Joins two versions of one thing, field by field: the later change wins. `base`: when both were last the same. */
function join(a, b, fields, base) {
  const [x, y] = [a, b], out = { ...x, t: {} }; let older = [...(x.older ?? []), ...(y.older ?? [])];
  out.at = Math.min(x.at, y.at);
  for (const f of fields) {
    const tx = when(x, f), ty = when(y, f), sx = JSON.stringify(x[f] ?? null), sy = JSON.stringify(y[f] ?? null);
    const win = tx > ty || (tx === ty && sx >= sy) ? x : y, lose = win === x ? y : x, tw = Math.max(tx, ty), tl = Math.min(tx, ty);
    out[f] = win[f]; if (tw !== out.at) out.t[f] = tw;
    if (sx !== sy && PRECIOUS.includes(f) && base > 0 && tl > base && lose[f]) older.push({ f, v: lose[f], at: tl });
  }
  if (x.log || y.log) {
    const seen = new Map(); for (const e of [...(x.log ?? []), ...(y.log ?? [])]) seen.set(e[0] + ':' + e[1], e);
    const off = new Set([...(x.undone ?? []), ...(y.undone ?? [])]); if (off.size) out.undone = [...off].sort((p, q) => p - q).slice(-40); // answers that were taken back, so that no other copy brings them again
    out.log = [...seen.values()].filter(e => !off.has(e[0])).sort((p, q) => p[0] - q[0] || p[1] - q[1]);
    // Marks: a moment of a video, a page, a line. One that was taken away on either side stays away.
    const mk = new Map(); for (const m of [...(x.marks ?? []), ...(y.marks ?? [])]) { const h = mk.get(m[0]); if (!h || (m[3] ?? 0) > (h[3] ?? 0) || (m[3] ?? 0) === (h[3] ?? 0) && JSON.stringify(m) > JSON.stringify(h)) mk.set(m[0], m); } out.marks = [...mk.values()].sort((p, q) => p[0] - q[0]);
    const keep = new Map(); for (const o of older) keep.set(o.f + o.at + o.v, o); out.older = [...keep.values()].sort((p, q) => p.at - q.at).slice(-12);
  }
  return out;
}
export function merge(a, b, base = 0) {
  const out = empty();
  for (const [k, fields] of [['topics', TOPIC_FIELDS], ['items', FIELDS]]) for (const id of new Set([...Object.keys(a[k]), ...Object.keys(b[k])])) { const x = a[k][id], y = b[k][id]; out[k][id] = x && y ? join(x, y, fields, base) : x ?? y; }
  return out;
}

/** Takes a kept copy back in. What is in it lives again, also when it was deleted here since. Gives the library and what the copy brought: `added` things, `revived` ones. */
export function restore(lib, copy, now = Date.now()) {
  const out = merge(lib, copy); let added = 0, revived = 0;
  for (const [k, fields] of [['topics', TOPIC_FIELDS], ['items', FIELDS]]) for (const [id, x] of Object.entries(copy[k])) {
    if (x.del) continue; const had = lib[k][id]; if (!had) { if (k === 'items') added++; continue; } if (k === 'items' && had.del) revived++; if (!out[k][id].del) continue;
    const bare = !had.title && !had.name && !had.note; out[k][id] = change(out[k][id], bare ? Object.fromEntries(fields.map(f => [f, x[f]])) : { del: 0 }, now);
  } return { lib: out, added, revived };
}
/** Undoes what was brought along and nothing else: `was` and `then` are the library before and after it, `lib` is the one of now. */
export function takeBack(lib, was, then, now = Date.now()) {
  const out = { ...lib, topics: { ...lib.topics }, items: { ...lib.items } };
  const used = id => Object.values(out.items).some(i => !i.del && i.topic === id);
  for (const [k, fields] of [['items', FIELDS], ['topics', TOPIC_FIELDS]]) for (const [id, b] of Object.entries(then[k])) {
    const a = was[k][id], x = out[k][id]; if (a === b || !x) continue; if (!a) { if (!x.del && (k === 'items' || !used(id))) out[k][id] = change(x, { del: now }, now); continue; }
    const back = {}; for (const f of fields) if (JSON.stringify(a[f]) !== JSON.stringify(b[f]) && JSON.stringify(x[f]) === JSON.stringify(b[f])) back[f] = a[f]; if (k === 'topics' && a.del && used(id)) delete back.del; if (Object.keys(back).length) out[k][id] = change(x, back, now);
  } return out;
}

/** What was deleted long ago is really removed; for a year only the bare fact is kept, so that no old device brings it back. */
export function tidy(lib, now = Date.now()) {
  const out = empty();
  for (const k of ['topics', 'items']) for (const x of Object.values(lib[k])) {
    if (x.del && now - x.del > 400 * DAY) continue;
    out[k][x.id] = x.del && now - x.del > 30 * DAY && (x.title || x.name || x.note) ? (k === 'items' ? { ...makeItem({ id: x.id, at: x.at, topic: x.topic }), del: x.del, t: x.t } : { ...x, name: '' }) : x;
  }
  return out;
}

export const topicsOf = lib => Object.values(lib.topics).filter(t => !t.del).sort((a, b) => a.at - b.at || (a.id < b.id ? -1 : 1));
export const itemsOf = (lib, topic) => Object.values(lib.items).filter(i => !i.del && (topic === undefined || i.topic === topic)).sort((a, b) => b.at - a.at || (a.id < b.id ? -1 : 1));
export const trashOf = lib => Object.values(lib.items).filter(i => i.del && (i.title || i.note)).sort((a, b) => b.del - a.del);

/** When it returns. `until`: the day by which the topic has to be known; until then nothing stays away for more than half of the time that is left. */
export function stateOf(item, until = 0, now = Date.now()) {
  const log = item.log.some(e => e[0] > now + DAY) ? item.log.filter(e => e[0] <= now + DAY) : item.log; // a clock that was wrong once must not send a thing away for years
  const m = memory(item.id, item.at, log), last = log.length ? Math.max(...log.map(e => e[0])) : 0; if (item.returnAt && (item.t.returnAt ?? item.at) > last) { m.due = item.returnAt; return m; }
  if (until && m.visits && m.last < until) m.due = Math.min(m.due, m.last + Math.max(DAY, Math.floor((until - m.last) / 2))); return m;
}
export const untilOf = (lib, i) => { const t = lib.topics[i.topic]; return t && !t.del ? t.until ?? 0 : 0; };
/** What was marked in it: [when, where, words]. where: t83 a second, p4 a page, b12 a paragraph, c2:7:3 a cell (sheet, row, column). */
export const marksOf = i => (i.marks ?? []).filter(m => !m[3]);
/** How often in a row it was sent away unseen. */
export function skips(i) { let n = 0; for (const e of i.log.slice().sort((a, b) => b[0] - a[0])) { if (e[1] !== LATER) break; n++; } return n; }
/** Things that speak about the same: the nearest first. `bag(i)`: its strong words. */
export function kin(lib, item, bag, n = 4) {
  const all = Object.values(lib.items).filter(i => !i.del), bags = new Map(all.map(i => [i.id, new Set(bag(i))])), known = new Map(); for (const b of bags.values()) for (const w of b) known.set(w, (known.get(w) ?? 0) + 1); const mine = bags.get(item.id) ?? new Set();
  return all.filter(i => i.id !== item.id).map(i => { let s = 0, n = 0; const b = bags.get(i.id); for (const w of b) if (mine.has(w)) { n += w[0] === '#' ? 2 : 1; s += Math.log(1 + all.length / known.get(w)); } return { i, n, s: s / Math.sqrt((b.size || 1) * (mine.size || 1)) }; }).filter(x => x.s >= (x.n > 1 ? .3 : 1.2)).sort((a, b) => b.s - a.s || (a.i.id < b.i.id ? -1 : 1)).slice(0, n).map(x => x.i);
}
/** 0 to 1: how clearly it is probably still remembered. */
export function clarity(item, now) { const m = stateOf(item, 0, now); return m.visits ? recall((now - m.last) / DAY, m.s) : 1; }
/** What has taken root: [when, paper, how deep (0 to 1)] for each thing that was once remembered for a week or longer, in the order they got there. It stays when the thing is forgotten later: paper remembers. */
export function grown(lib) {
  const out = []; for (const i of Object.values(lib.items)) { if (i.del || i.log.length < 2) continue; let r = known.get(i.log); if (!r) known.set(i.log, r = root(i)); if (r[0]) out.push([r[0], i.id, lib.topics[i.topic]?.paper ?? 7, Math.min(1, .4 + r[1] / 50)]); }
  return out.sort((a, b) => a[0] - b[0] || (a[1] < b[1] ? -1 : 1)).map(x => [x[0], x[2], Math.round(x[3] * 100) / 100]);
}
export const rooted = lib => grown(lib).map(x => [x[1], x[2]]);
const known = new WeakMap(); // a log never changes, it is replaced: so each is looked through once
function root(i) { const log = i.log.slice().sort((a, b) => a[0] - b[0] || a[1] - b[1]); let at = 0, most = 0; for (let k = 0; k < log.length; k++) { if (log[k][1] < 2) continue; const s = memory(i.id, i.at, log.slice(0, k + 1)).s; if (s >= 7 && !at) at = log[k][0]; most = Math.max(most, s); } return [at, most]; }

/** Who has come back. At most `limit` a day, the ones about to be forgotten first; what was looked at today counts. */
export function today(lib, now, zone, limit = 7) {
  const day = dayOf(now, zone), due = []; let done = 0;
  for (const i of Object.values(lib.items)) {
    if (i.del) continue; if (i.log.some(e => dayOf(e[0], zone) === day)) done++;
    if (i.still) continue; const m = stateOf(i, untilOf(lib, i), now); if (dayOf(m.due, zone) <= day) due.push({ i, m, r: m.visits ? recall((now - m.last) / DAY, m.s) : 2 });
  }
  due.sort((a, b) => a.r - b.r || a.m.due - b.m.due || (a.i.id < b.i.id ? -1 : 1));
  const room = limit ? Math.max(0, limit - done) : due.length;
  return { items: due.slice(0, room).map(x => x.i), waiting: Math.max(0, due.length - room), done };
}
/** The coming days: how many return on each. days[0] is tomorrow. */
export function coming(lib, now, zone, n = 30) { const day = dayOf(now, zone), days = Array.from({ length: n }, () => []); for (const i of Object.values(lib.items)) { if (i.del || i.still) continue; const k = dayOf(stateOf(i, untilOf(lib, i), now).due, zone) - day - 1; if (k >= 0 && k < n) days[k].push(i); } return days; }

/** On a day on which nothing came back: one saved thing, another one each day. First of all one that was not looked at for some days and does not return tomorrow anyway; in a small library also one that rested only yesterday. The same in Kotlin: core/Calls.kt. */
export function forQuiet(lib, now, zone) {
  const day = dayOf(now, zone), looked = (i, d) => i.log.some(e => dayOf(e[0], zone) > day - d), rested = Object.values(lib.items).filter(i => !i.del && !i.still && dayOf(i.at, zone) < day && !looked(i, 2)), best = rested.filter(i => !looked(i, 3) && dayOf(stateOf(i, untilOf(lib, i), now).due, zone) > day + 1);
  return (best.length ? best : rested).map(i => [hash(i.id + day), i]).sort((a, b) => a[0] - b[0] || (a[1].id < b[1].id ? -1 : 1))[0]?.[1] ?? null;
}

/** How far away a thing is, as one of five ridges: tomorrow, this week, this month, this season, later. -1: it is here. */
export function ridgeOf(days) { return days <= 0 ? -1 : days <= 1 ? 0 : days <= 7 ? 1 : days <= 31 ? 2 : days <= 92 ? 3 : 4; }
/** What fits into the time somebody has. Always at least one. mins 0: not known, counted as `usual`. */
export function fitting(items, minutes, usual = 3) { const out = []; let sum = 0; for (const i of items) { const m = i.mins || usual; if (out.length && sum + m > minutes) continue; out.push(i); sum += m; } return out; }

/** Libraries of the first Revisitly (topics with their resources inside) and our own files. null: this is no library. */
export function read(json) {
  const o = json?.library ?? json; if (!o || typeof o !== 'object') return null;
  if (o.v === 2 && o.items && o.topics) {
    const out = empty(); // take only what we know, in the right shape: a file may come from anywhere
    for (const t of Object.values(o.topics)) if (t?.id && typeof t.at === 'number') out.topics[t.id] = { id: String(t.id), at: t.at, name: String(t.name ?? '').slice(0, 200), paper: (Number(t.paper) || 0) & 7, del: Number(t.del) || 0, until: Number(t.until) || 0, t: times(t.t, TOPIC_FIELDS) };
    for (const i of Object.values(o.items)) if (i?.id && typeof i.at === 'number') out.items[i.id] = makeItem({
      id: String(i.id), at: i.at, topic: String(i.topic ?? ''), kind: ['link', 'note', 'file'].includes(i.kind) ? i.kind : 'link', title: str(i.title), url: /^https?:/i.test(i.url ?? '') ? str(i.url, 20000) : '', note: str(i.note), ask: str(i.ask), answer: str(i.answer), gist: str(i.gist), file: str(i.file, 400), by: str(i.by, 200), mins: Math.max(0, Math.min(6000, Number(i.mins) || 0)), text: str(i.text, 2000),
      marks: Array.isArray(i.marks) ? i.marks.filter(m => Array.isArray(m) && m[0] > 0 && /^([tpb]\d+|c\d+:\d+:\d+)$/.test(m[1])).map(m => m[3] ? [m[0], m[1], '', 1] : [m[0], m[1], str(m[2])]).slice(-500) : [],
      tags: Array.isArray(i.tags) ? i.tags.map(x => str(x, 60)).filter(Boolean).slice(0, 20) : [], returnAt: Number(i.returnAt) || 0, still: !!i.still, opened: Number(i.opened) || 0, del: Number(i.del) || 0,
      log: Array.isArray(i.log) ? i.log.filter(e => Array.isArray(e) && e[0] > 0 && [0, 1, 2, 3].includes(e[1])).map(e => [e[0], e[1]]) : [], older: Array.isArray(i.older) ? i.older.filter(e => PRECIOUS.includes(e?.f) && e.at > 0).map(e => ({ f: e.f, v: str(e.v), at: e.at })).slice(-12) : [], t: times(i.t, FIELDS), ...(Array.isArray(i.undone) && i.undone.some(x => x > 0) ? { undone: i.undone.filter(x => x > 0).slice(-40) } : {}) });
    return out;
  }
  if (Array.isArray(o.topics)) {
    const out = empty(), colours = ['#2F6B52', '#B8752A', '#6C5B8F', '#3B7187'], papers = [2, 1, 5, 3], ms = x => Date.parse(x) || Date.parse(o.updatedAt) || 0;
    for (const t of o.topics) {
      if (!t?.id || t.deleted) continue; const at = ms(t.createdAt); out.topics[t.id] = makeTopic(str(t.title, 200), papers[Math.max(0, colours.indexOf(t.color))], at, String(t.id));
      for (const r of t.resources ?? []) if (r?.id) { const made = ms(r.createdAt), was = ms(r.updatedAt); out.items[r.id] = makeItem({ id: String(r.id), at: made, topic: String(t.id), kind: r.url ? 'link' : r.kind === 'link' ? 'note' : r.kind === 'file' || r.kind === 'pdf' ? 'file' : 'note', title: str(r.title), url: /^https?:/i.test(r.url ?? '') ? r.url : '', note: str(r.note), tags: (r.tags ?? []).map(String), opened: r.status && r.status !== 'unread' ? was : 0, returnAt: r.nextReviewAt ? ms(r.nextReviewAt) : 0, t: r.nextReviewAt ? { returnAt: Math.max(was, made + 1) } : {} }); }
    }
    return out;
  }
  return null;
}
/** Words of a person are never cut: a limit is only there against a broken file. */
const str = (x, n = 4e6) => String(x ?? '').slice(0, n);
const times = (t, fields) => Object.fromEntries(Object.entries(t ?? {}).filter(([k, v]) => fields.includes(k) && typeof v === 'number'));
