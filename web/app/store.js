// The library on this device: kept in the browser's own database, joined with what other tabs wrote.
import { empty, merge, change, makeItem, makeTopic, tidy, read, topicsOf, newId } from '../core/library.js';

const DB = 'revisitly', CHANNEL = 'revisitly', STORES = ['kv', 'files', 'looks', 'copies', 'words'];
let db; const open = () => db ??= new Promise((ok, no) => { const r = indexedDB.open(DB, 2); r.onupgradeneeded = () => { for (const n of STORES) if (!r.result.objectStoreNames.contains(n)) r.result.createObjectStore(n); }; r.onsuccess = () => ok(r.result); r.onerror = () => no(r.error); });
const run = async (store, mode, f) => { const d = await open(); return new Promise((ok, no) => { const t = d.transaction(store, mode), r = f(t.objectStore(store)); t.oncomplete = () => ok(r?.result); t.onerror = t.onabort = () => no(t.error); }); };
const shelf = name => ({ put: (id, x) => run(name, 'readwrite', s => s.put(x, id)), get: id => run(name, 'readonly', s => s.get(id)), drop: id => run(name, 'readwrite', s => s.delete(id)), ids: () => run(name, 'readonly', s => s.getAllKeys()), all: async () => { const [k, v] = await Promise.all([run(name, 'readonly', s => s.getAllKeys()), run(name, 'readonly', s => s.getAll())]); return new Map(k.map((id, n) => [id, v[n]])); } });
/** files: what was attached. looks: covers and facts. copies: pages kept as they were. words: everything that can be searched. */
export const files = shelf('files'), looks = shelf('looks'), copies = shelf('copies'), words = shelf('words'), kv = shelf('kv');

const PREFS = { started: false, sky: 'clock', limit: 7, sound: true, still: false, name: '', email: '', synced: 0, last: '', flicked: false, call: -1, by: '', helper: false };
const heard = new Set(); let timer, tabs, broken = '';
export const store = {
  lib: empty(), prefs: { ...PREFS },
  on(f) { heard.add(f); return () => heard.delete(f); },
  tell(why) { heard.forEach(f => f(why)); },
  get broken() { return broken; },
  async start() {
    try {
      const [lib, prefs] = await Promise.all([run('kv', 'readonly', s => s.get('library')), run('kv', 'readonly', s => s.get('prefs'))]);
      if (lib) this.lib = tidy(read(lib) ?? empty()); if (prefs) this.prefs = { ...PREFS, ...prefs };
    } catch (e) { broken = 'This browser does not let Revisitly keep anything (a private window, perhaps). What you save now is gone when you close the page.'; }
    if ('BroadcastChannel' in self) { tabs = new BroadcastChannel(CHANNEL); tabs.onmessage = async () => { try { const l = await run('kv', 'readonly', s => s.get('library')); if (l) { this.lib = merge(this.lib, read(l)); this.tell('tab'); } } catch {} }; }
    addEventListener('visibilitychange', () => { if (document.visibilityState === 'hidden') this.flush(); }); addEventListener('pagehide', () => this.flush());
  },
  set(lib, why = 'change') { this.lib = lib; this.tell(why); clearTimeout(timer); timer = setTimeout(() => this.flush(), 200); },
  async flush() { clearTimeout(timer); if (broken) return; try { await run('kv', 'readwrite', s => s.put(this.lib, 'library')); tabs?.postMessage(1); } catch (e) { broken = 'The browser has no room left for your library. Export it under You, so that nothing is lost.'; this.tell('broken'); } },
  pref(patch) { this.prefs = { ...this.prefs, ...patch }; run('kv', 'readwrite', s => s.put(this.prefs, 'prefs')).catch(() => {}); this.tell('prefs'); },

  // ---- what a person does
  item: id => { const i = store.lib.items[id]; return i && !i.del ? i : null; },
  topic: id => { const t = store.lib.topics[id]; return t && !t.del ? t : null; },
  addTopic(name, paper) { const all = topicsOf(this.lib), used = new Set(all.map(t => t.paper)); const p = paper ?? [0, 3, 1, 4, 2, 5, 6, 7].find(x => !used.has(x)) ?? all.length % 8, t = makeTopic(name.trim().slice(0, 80), p); this.set({ ...this.lib, topics: { ...this.lib.topics, [t.id]: t } }); return t; },
  addItem(o) { const i = makeItem(o); this.set({ ...this.lib, items: { ...this.lib.items, [i.id]: i } }); navigator.storage?.persist?.(); return i; },
  edit(id, patch) { const i = this.lib.items[id]; if (i) this.set({ ...this.lib, items: { ...this.lib.items, [id]: change(i, patch) } }); },
  editTopic(id, patch) { const t = this.lib.topics[id]; if (t) this.set({ ...this.lib, topics: { ...this.lib.topics, [id]: change(t, patch) } }); },
  answer(id, g, now = Date.now()) { const i = this.lib.items[id]; if (!i) return; const n = g > 0 && !i.opened ? change(i, { opened: now }, now) : i; this.set({ ...this.lib, items: { ...this.lib.items, [id]: { ...n, log: [...n.log, [now, g]] } } }); },
  unanswer(id, now) { const i = this.lib.items[id]; if (i) this.set({ ...this.lib, items: { ...this.lib.items, [id]: { ...i, log: i.log.filter(e => e[0] !== now) } } }); },
  /** The topic goes; its things move to another one, or go with it. */
  dropTopic(id, moveTo) { const now = Date.now(), items = { ...this.lib.items }; for (const i of Object.values(items)) if (i.topic === id && !i.del) items[i.id] = change(i, moveTo ? { topic: moveTo } : { del: now }, now); const before = this.lib; this.set({ ...this.lib, items, topics: { ...this.lib.topics, [id]: change(this.lib.topics[id], { del: now }, now) } }); return () => { const l = store.lib, b = { ...l.items }; for (const i of Object.values(before.items)) if (i.topic === id && !i.del) b[i.id] = change(b[i.id], { topic: id, del: 0 }); store.set({ ...l, items: b, topics: { ...l.topics, [id]: change(l.topics[id], { del: 0 }) } }); }; },
  async wipe() { this.lib = empty(); this.prefs = { ...PREFS }; const d = await open(); await new Promise(ok => { const t = d.transaction(STORES, 'readwrite'); STORES.forEach(n => t.objectStore(n).clear()); t.oncomplete = ok; }); tabs?.postMessage(1); },
};
export { newId };
