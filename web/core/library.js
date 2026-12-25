// The library: topics and the things in them. Everything is kept on the device; two copies can always be joined.
import { memory, recall, dayOf, DAY, LATER } from './schedule.js';

export const FIELDS = ['topic', 'kind', 'title', 'url', 'note', 'ask', 'answer', 'gist', 'tags', 'returnAt', 'still', 'opened', 'del', 'file'];
export const TOPIC_FIELDS = ['name', 'paper', 'del'];
const PRECIOUS = ['title', 'note', 'ask', 'answer'];   // words of the person: the losing side is kept too
export const empty = () => ({ v: 2, topics: {}, items: {} });
export const newId = (now = Date.now()) => now.toString(36) + '-' + Array.from(crypto.getRandomValues(new Uint8Array(6)), b => (b % 36).toString(36)).join('');

export function makeItem(o, now = Date.now()) { return { id: o.id ?? newId(now), at: o.at ?? now, topic: '', kind: 'link', title: '', url: '', note: '', ask: '', answer: '', gist: '', tags: [], returnAt: 0, still: false, opened: 0, del: 0, file: '', log: [], older: [], t: {}, ...o }; }
export function makeTopic(name, paper, now = Date.now(), id = newId(now)) { return { id, at: now, name, paper, del: 0, t: {} }; }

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
    out.log = [...seen.values()].sort((p, q) => p[0] - q[0] || p[1] - q[1]);
    const keep = new Map(); for (const o of older) keep.set(o.f + o.at + o.v, o); out.older = [...keep.values()].sort((p, q) => p.at - q.at).slice(-12);
  }
  return out;
}
export function merge(a, b, base = 0) {
  const out = empty();
  for (const [k, fields] of [['topics', TOPIC_FIELDS], ['items', FIELDS]]) for (const id of new Set([...Object.keys(a[k]), ...Object.keys(b[k])])) { const x = a[k][id], y = b[k][id]; out[k][id] = x && y ? join(x, y, fields, base) : x ?? y; }
  return out;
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

export function stateOf(item) { const m = memory(item.id, item.at, item.log); const last = item.log.length ? Math.max(...item.log.map(e => e[0])) : 0; if (item.returnAt && (item.t.returnAt ?? item.at) > last) m.due = item.returnAt; return m; }
/** 0 to 1: how clearly it is probably still remembered. */
export function clarity(item, now) { const m = stateOf(item); return m.visits ? recall((now - m.last) / DAY, m.s) : 1; }

/** Who has come back. At most `limit` a day, the ones about to be forgotten first; what was looked at today counts. */
export function today(lib, now, zone, limit = 7) {
  const day = dayOf(now, zone), due = []; let done = 0;
  for (const i of Object.values(lib.items)) {
    if (i.del) continue; if (i.log.some(e => dayOf(e[0], zone) === day)) done++;
    if (i.still) continue; const m = stateOf(i); if (dayOf(m.due, zone) <= day) due.push({ i, m, r: m.visits ? recall((now - m.last) / DAY, m.s) : 2 });
  }
  due.sort((a, b) => a.r - b.r || a.m.due - b.m.due || (a.i.id < b.i.id ? -1 : 1));
  const room = limit ? Math.max(0, limit - done) : due.length;
  return { items: due.slice(0, room).map(x => x.i), waiting: Math.max(0, due.length - room), done };
}
/** The coming days: how many return on each. days[0] is tomorrow. */
export function coming(lib, now, zone, n = 30) { const day = dayOf(now, zone), days = Array.from({ length: n }, () => []); for (const i of Object.values(lib.items)) { if (i.del || i.still) continue; const k = dayOf(stateOf(i).due, zone) - day - 1; if (k >= 0 && k < n) days[k].push(i); } return days; }

/** Libraries of the first Revisitly (topics with their resources inside) and our own files. null: this is no library. */
export function read(json) {
  const o = json?.library ?? json; if (!o || typeof o !== 'object') return null;
  if (o.v === 2 && o.items && o.topics) {
    const out = empty(); // take only what we know, in the right shape: a file may come from anywhere
    for (const t of Object.values(o.topics)) if (t?.id && typeof t.at === 'number') out.topics[t.id] = { id: String(t.id), at: t.at, name: String(t.name ?? '').slice(0, 200), paper: (Number(t.paper) || 0) & 7, del: Number(t.del) || 0, t: times(t.t, TOPIC_FIELDS) };
    for (const i of Object.values(o.items)) if (i?.id && typeof i.at === 'number') out.items[i.id] = makeItem({
      id: String(i.id), at: i.at, topic: String(i.topic ?? ''), kind: ['link', 'note', 'file'].includes(i.kind) ? i.kind : 'link', title: str(i.title, 1000), url: /^https?:/i.test(i.url ?? '') ? str(i.url, 4000) : '', note: str(i.note, 100000), ask: str(i.ask, 4000), answer: str(i.answer, 8000), gist: str(i.gist, 4000), file: str(i.file, 400),
      tags: Array.isArray(i.tags) ? i.tags.map(x => str(x, 60)).filter(Boolean).slice(0, 20) : [], returnAt: Number(i.returnAt) || 0, still: !!i.still, opened: Number(i.opened) || 0, del: Number(i.del) || 0,
      log: Array.isArray(i.log) ? i.log.filter(e => Array.isArray(e) && e[0] > 0 && [0, 1, 2, 3].includes(e[1])).map(e => [e[0], e[1]]) : [], older: Array.isArray(i.older) ? i.older.filter(e => PRECIOUS.includes(e?.f) && e.at > 0).map(e => ({ f: e.f, v: str(e.v, 100000), at: e.at })).slice(-12) : [], t: times(i.t, FIELDS) });
    return out;
  }
  if (Array.isArray(o.topics)) {
    const out = empty(), colours = ['#2F6B52', '#B8752A', '#6C5B8F', '#3B7187'], papers = [2, 1, 5, 3], ms = x => Date.parse(x) || Date.parse(o.updatedAt) || 0;
    for (const t of o.topics) {
      if (!t?.id || t.deleted) continue; const at = ms(t.createdAt); out.topics[t.id] = makeTopic(str(t.title, 200), papers[Math.max(0, colours.indexOf(t.color))], at, String(t.id));
      for (const r of t.resources ?? []) if (r?.id) { const made = ms(r.createdAt), was = ms(r.updatedAt); out.items[r.id] = makeItem({ id: String(r.id), at: made, topic: String(t.id), kind: r.url ? 'link' : r.kind === 'link' ? 'note' : r.kind === 'file' || r.kind === 'pdf' ? 'file' : 'note', title: str(r.title, 1000), url: /^https?:/i.test(r.url ?? '') ? r.url : '', note: str(r.note, 100000), tags: (r.tags ?? []).map(String), opened: r.status && r.status !== 'unread' ? was : 0, returnAt: r.nextReviewAt ? ms(r.nextReviewAt) : 0, t: r.nextReviewAt ? { returnAt: Math.max(was, made + 1) } : {} }); }
    }
    return out;
  }
  return null;
}
const str = (x, n) => String(x ?? '').slice(0, n);
const times = (t, fields) => Object.fromEntries(Object.entries(t ?? {}).filter(([k, v]) => fields.includes(k) && typeof v === 'number'));
