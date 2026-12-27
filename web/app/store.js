// The library on this device: kept in the browser's own database, joined with what other tabs wrote.
import { empty, merge, change, makeItem, makeTopic, tidy, read, topicsOf, newId } from '../core/library.js';

const DB = 'revisitly', CHANNEL = 'revisitly', STORES = ['kv', 'files', 'looks', 'copies', 'words'];
// A browser may close the database while the page is open (it cleans up, or another tab needs a newer one). Then it is opened again.
let db; const open = () => db ??= new Promise((ok, no) => { const r = indexedDB.open(DB, 2); r.onupgradeneeded = () => { for (const n of STORES) if (!r.result.objectStoreNames.contains(n)) r.result.createObjectStore(n); }; r.onsuccess = () => { const d = r.result; d.onclose = () => db = null; d.onversionchange = () => { d.close(); db = null; }; ok(d); }; r.onerror = () => { db = null; no(r.error); }; });
const once = async (store, mode, f) => { const d = await open(); return new Promise((ok, no) => { const t = d.transaction(store, mode), r = f(t.objectStore(store), t); t.oncomplete = () => ok(r?.result); t.onerror = t.onabort = () => no(t.error ?? r?.error ?? new Error('stopped')); }); };
const run = async (...a) => { try { return await once(...a); } catch (e) { if (!/^(InvalidState|Unknown|Abort)Error$/.test(e?.name)) throw e; db = null; return once(...a); } };
/** Written at once, also when the page is being closed. */
const put = (x, id) => (s, t) => { const r = s.put(x, id); t.commit?.(); return r; };
const shelf = name => ({ put: (id, x) => run(name, 'readwrite', put(x, id)), get: id => run(name, 'readonly', s => s.get(id)), drop: id => run(name, 'readwrite', s => s.delete(id)), ids: () => run(name, 'readonly', s => s.getAllKeys()), all: async () => { const [k, v] = await Promise.all([run(name, 'readonly', s => s.getAllKeys()), run(name, 'readonly', s => s.getAll())]); return new Map(k.map((id, n) => [id, v[n]])); } });
/** files: what was attached. looks: covers and facts. copies: pages kept as they were. words: everything that can be searched. */
export const files = shelf('files'), looks = shelf('looks'), copies = shelf('copies'), words = shelf('words'), kv = shelf('kv');

const PREFS = { started: false, sky: 'clock', limit: 7, sound: true, still: false, name: '', email: '', synced: 0, last: '', flicked: false, call: -1, by: '', /* one bit for each day, Monday first */ days: 127, quiet: true, helper: false, /* a browser that asks not to be followed is not even counted */ count: !navigator.globalPrivacyControl };
const heard = new Set(); let timer, tabs, broken = '', unsaved = false, writing = null, era = 0, stamp = 0, over = false;
const FULL = 'Your newest changes are here as long as this page is open, but the browser has no room to keep them. Take everything with you as one archive, or make room.';
const token = () => Math.random() + 1; const same = (a, b) => ['topics', 'items'].every(k => Object.keys(a[k]).every(id => JSON.stringify(a[k][id]) === JSON.stringify(b[k][id])));
/** Another tab removed everything: this one lets go of its copy as well and starts afresh. */
const afresh = () => { if (over) return; over = true; unsaved = false; clearTimeout(timer); location.hash = ''; location.reload(); };
export const store = {
  lib: empty(), prefs: { ...PREFS },
  on(f) { heard.add(f); return () => heard.delete(f); },
  tell(why) { heard.forEach(f => f(why)); },
  get broken() { return broken; },
  async start() {
    try {
      const [lib, prefs, e, m] = await Promise.all(['library', 'prefs', 'era', 'stamp'].map(k => run('kv', 'readonly', s => s.get(k)))); era = e ?? 0; stamp = m ?? 0;
      if (lib) this.lib = tidy(read(lib) ?? empty()); if (prefs) this.prefs = { ...PREFS, /* who chose an hour before there were calls on quiet days agreed to fewer */ quiet: !(prefs.call >= 0), ...prefs };
    } catch (e) { broken = 'This browser does not let Revisitly keep anything (a private window, perhaps). What you save now is gone when you close the page.'; }
    if ('BroadcastChannel' in self) { tabs = new BroadcastChannel(CHANNEL); tabs.onmessage = async e => { if (e.data === 'wiped') return afresh(); try { if (e.data === 'prefs') { const p = await run('kv', 'readonly', s => s.get('prefs')); this.prefs = { ...PREFS, ...p }; return this.tell('prefs'); }
      const l = await run('kv', 'readonly', s => s.get('library')); if (!l) return; const there = read(l), all = merge(this.lib, there); if (!same(all, there)) this.later(); if (same(all, this.lib)) return; this.lib = all; this.tell('tab'); } catch {} }; }
    const now = () => { if ((unsaved || writing) && !over) { clearTimeout(timer); const next = token(); run('kv', 'readwrite', (s, t) => { s.put(this.lib, 'library'); s.put(next, 'stamp'); t.commit?.(); }).then(() => { stamp = next; unsaved = false; tabs?.postMessage(1); }, () => {}); } }; addEventListener('visibilitychange', () => { if (document.visibilityState === 'hidden') now(); }); addEventListener('pagehide', now);
  },
  set(lib, why = 'change') { this.lib = lib; this.later(broken ? 1500 : 30); this.tell(why); },
  later(ms = 30) { unsaved = true; clearTimeout(timer); if (ms < 100 && document.visibilityState === 'hidden') return void this.flush(); timer = setTimeout(() => this.flush(), ms); },
  /** One writes at a time. What another tab wrote in the meantime is joined in the same breath, so that nothing is overwritten. */
  async flush() {
    clearTimeout(timer); if (writing) { await writing; if (!unsaved) return; } if (over || !unsaved) return;
    unsaved = false; const mine = this.lib, next = token(); let joined = null, gone = false;
    writing = run('kv', 'readwrite', s => { s.get('era').onsuccess = e => { if ((e.target.result ?? 0) !== era) { gone = true; return; } s.get('stamp').onsuccess = e => { const write = l => { s.put(l, 'library'); s.put(next, 'stamp'); }; if ((e.target.result ?? 0) === stamp) write(mine); else s.get('library').onsuccess = e => { const l = e.target.result && read(e.target.result); joined = l ? merge(mine, l) : mine; write(joined); }; }; }; })
      .then(() => { if (gone) return afresh(); stamp = next; const was = broken; broken = ''; tabs?.postMessage(1); if (joined && !same(joined, this.lib)) { this.lib = merge(this.lib, joined); this.tell('tab'); } if (was) this.tell('mended'); }, () => { unsaved = true; const was = broken; broken = FULL; if (!was) this.tell('broken'); clearTimeout(timer); timer = setTimeout(() => this.flush(), 20000); }).finally(() => { writing = null; });
    await writing;
  },
  /** Where somebody stopped reading, on this device only. */
  place: id => run('kv', 'readonly', s => s.get('places')).then(p => p?.[id]?.[0], () => 0),
  keepPlace: (id, at) => run('kv', 'readwrite', s => { s.get('places').onsuccess = e => { const p = { ...e.target.result }; if (at) p[id] = [at, Date.now()]; else delete p[id]; s.put(Object.fromEntries(Object.entries(p).sort((a, b) => b[1][1] - a[1][1]).slice(0, 300)), 'places'); }; }).catch(() => {}),
  pref(patch) { this.prefs = { ...this.prefs, ...patch }; run('kv', 'readwrite', s => { s.get('prefs').onsuccess = e => s.put({ ...PREFS, ...e.target.result, ...patch }, 'prefs'); }).then(() => tabs?.postMessage('prefs'), () => {}); this.tell('prefs'); },

  // ---- what a person does
  item: id => { const i = store.lib.items[id]; return i && !i.del ? i : null; },
  topic: id => { const t = store.lib.topics[id]; return t && !t.del ? t : null; },
  addTopic(name, paper) { const all = topicsOf(this.lib), used = new Set(all.map(t => t.paper)); const p = paper ?? [0, 3, 1, 4, 2, 5, 6, 7].find(x => !used.has(x)) ?? all.length % 8, t = makeTopic(name.trim().slice(0, 80), p); this.set({ ...this.lib, topics: { ...this.lib.topics, [t.id]: t } }); return t; },
  addItem(o) { const i = makeItem(o); this.set({ ...this.lib, items: { ...this.lib.items, [i.id]: i } }); navigator.storage?.persist?.(); return i; },
  edit(id, patch) { const i = this.lib.items[id]; if (i) this.set({ ...this.lib, items: { ...this.lib.items, [id]: change(i, patch) } }); },
  editTopic(id, patch) { const t = this.lib.topics[id]; if (t) this.set({ ...this.lib, topics: { ...this.lib.topics, [id]: change(t, patch) } }); },
  answer(id, g, now = Date.now()) { const i = this.lib.items[id]; if (!i) return; const n = g > 0 && !i.opened ? change(i, { opened: now }, now) : i; this.set({ ...this.lib, items: { ...this.lib.items, [id]: { ...n, log: [...n.log, [now, g]] } } }); },
  unanswer(id, now) { const i = this.lib.items[id]; if (i) this.set({ ...this.lib, items: { ...this.lib.items, [id]: { ...i, log: i.log.filter(e => e[0] !== now), undone: [...(i.undone ?? []), now].slice(-40) } } }); },
  /** The topic goes; its things move to another one, or go with it. */
  dropTopic(id, moveTo) { const now = Date.now(), items = { ...this.lib.items }; for (const i of Object.values(items)) if (i.topic === id && !i.del) items[i.id] = change(i, moveTo ? { topic: moveTo } : { del: now }, now); const before = this.lib; this.set({ ...this.lib, items, topics: { ...this.lib.topics, [id]: change(this.lib.topics[id], { del: now }, now) } }); return () => { const l = store.lib, b = { ...l.items }; for (const i of Object.values(before.items)) if (i.topic === id && !i.del) b[i.id] = change(b[i.id], { topic: id, del: 0 }); store.set({ ...l, items: b, topics: { ...l.topics, [id]: change(l.topics[id], { del: 0 }) } }); }; },
  async wipe() { over = true; clearTimeout(timer); await writing; this.lib = empty(); const out = !this.prefs.count; this.prefs = { ...PREFS, count: !out && PREFS.count }; const d = await open(); await new Promise((ok, no) => { const t = d.transaction(STORES, 'readwrite'); STORES.forEach(n => t.objectStore(n).clear()); t.objectStore('kv').put(token(), 'era'); if (out) t.objectStore('kv').put({ ...PREFS, count: false }, 'prefs'); t.oncomplete = ok; t.onerror = t.onabort = () => no(t.error); }); tabs?.postMessage('wiped'); },
};
export { newId };
