// Makes the app work without a connection. A new version is fetched quietly and used from the next visit on.
// Its name is written by tools/stamp.mjs.
const NAME = 'revisitly-b898dcf778', HERE = new URL('./', location).pathname, UP = new URL('../', location).pathname;
const FILES = ['', 'app.css', 'main.js', 'store.js', 'dom.js', 'ui.js', 'scene.js', 'sound.js', 'today.js', 'library.js', 'item.js', 'search.js', 'you.js', 'start.js', 'catch.js', 'visit.js', 'viewer.js', 'looks.js', 'cover.js', 'photo.js', 'days.js', 'above.js', 'call.js', 'rim.js', 'layers.js', 'sync.js', 'count.js', 'mind.js', 'app.webmanifest'].map(f => HERE + f).concat(['base.css', 'config.json', 'fonts/cut.woff2', 'fonts/cut-black.woff2', 'fonts/own.woff2', 'fonts/plain.woff2', 'fonts/plain-medium.woff2', 'fonts/plain-bold.woff2', 'icons/icon.svg', 'icons/icon-192.png', 'core/library.js', 'core/schedule.js', 'core/text.js', 'core/importer.js', 'core/kinds.js', 'core/unpack.js', 'core/zip.js', 'lib/pdf/pdf.js', 'lib/pdf/pdf.worker.js', 'world/world.js', 'world/flock.js', 'world/math.js', 'world/glyph.js', 'world/bird.json', 'world/sky.json', 'world/world.glsl'].map(f => UP + f));
const MORE = 'revisitly-more', SELDOM = UP + 'lib/pdf/'; // signs and letters some PDF files ask for: kept from their first use on
addEventListener('install', e => e.waitUntil(caches.open(NAME).then(c => c.addAll(FILES.map(f => new Request(f, { cache: 'reload' }))))));
addEventListener('activate', e => e.waitUntil(caches.keys().then(ks => Promise.all(ks.filter(k => k.startsWith('revisitly-') && k !== NAME && k !== MORE).map(k => caches.delete(k)))).then(() => clients.claim())));
// A new version waits until the app is opened afresh, and takes over only when no other window still runs the old one.
addEventListener('message', e => { if (e.data !== 'now') return; e.waitUntil(clients.matchAll({ type: 'window', includeUncontrolled: true }).then(l => { const alone = l.filter(c => new URL(c.url).pathname.startsWith(HERE)).length < 2; e.ports[0]?.postMessage(alone); if (alone) return skipWaiting(); })); });
addEventListener('fetch', e => {
  const u = new URL(e.request.url); if (e.request.method !== 'GET' || u.origin !== location.origin) return; const path = u.pathname === HERE || u.pathname === HERE + 'index.html' ? HERE : u.pathname, seldom = path.startsWith(SELDOM) && !FILES.includes(path); if (!seldom && !FILES.includes(path)) return;
  // The kept copy, at once and all of one version. The connection is only asked for what is not here.
  e.respondWith((async () => { const c = await caches.open(seldom ? MORE : NAME), old = await c.match(path); if (old) return old; const r = await fetch(path, { cache: 'no-cache' }); if (r.ok) await c.put(path, r.clone()); return r; })());
});
// The daily call: when the browser wakes an installed app by itself, or an open tab says that it is time. Once a day, not before the person's hour, only on their days, and not in the night if the computer was off.
const shelf = (mode, f) => new Promise((ok, no) => { const r = indexedDB.open('revisitly'); r.onerror = () => no(r.error); r.onsuccess = () => { try { const t = r.result.transaction('kv', mode), q = f(t.objectStore('kv')); t.oncomplete = () => { r.result.close(); ok(q?.result); }; t.onerror = () => no(t.error); } catch (e) { r.result.close(); no(e); } }; });
const dayNumber = d => Math.floor((d.getTime() - d.getTimezoneOffset() * 6e4 - 4 * 36e5) / 864e5);
/** What is to be said, or nothing. */
function words(p, now) {
  const m = now.getHours() * 60 + now.getMinutes(), day = dayNumber(now); if (!p || !(p.call >= 0) || m < p.call || m > Math.max(p.call + 60, 1320) || !((p.days ?? 127) >> (now.getDay() + 6) % 7 & 1) || p.last === now.toDateString()) return null;
  const end = new Date(now).setHours(28, 0, 0, 0), all = p.due.filter(t => t < end).length, seen = p.seen?.[0] === day ? p.seen[1] : 0, n = p.limit ? Math.min(all, Math.max(0, p.limit - seen)) : all;
  if (n) return { title: n === 1 ? 'One thing came back' : `${n} things came back`, body: n === 1 ? 'It sits on your page and waits.' : 'They sit on your page and wait.', to: './#/today' };
  const q = !seen && !all && p.quiet?.find(x => x[0] === day); return q ? { title: 'Do you still know this one?', body: q[2], to: './#/item/' + q[1] } : { };
}
let busy = null; const call = () => busy ??= (async () => {
  const p = await shelf('readonly', s => s.get('plan')).catch(() => null), now = new Date(), w = words(p, now); if (!w) return;
  await shelf('readwrite', s => s.put({ ...p, last: now.toDateString() }, 'plan')); // whoever is looking at the app needs no call
  if (w.title && !(await clients.matchAll({ type: 'window' })).some(c => c.visibilityState === 'visible')) await show(w);
})().finally(() => { busy = null; });
const show = w => registration.showNotification(w.title, { body: w.body, icon: '../icons/icon-192.png', badge: '../icons/icon-192.png', tag: 'back', data: w.to });
addEventListener('periodicsync', e => { if (e.tag === 'back') e.waitUntil(call()); });
addEventListener('message', e => { if (e.data === 'call') e.waitUntil(call()); if (e.data === 'sample') e.waitUntil(show({ title: 'This is how it calls', body: 'Once a day, at the hour you chose.', to: './#/today' })); });
addEventListener('notificationclick', e => { const to = e.notification.data ?? './#/today'; e.notification.close(); e.waitUntil(clients.matchAll({ type: 'window' }).then(async l => { if (!l[0]) return clients.openWindow(to); await l[0].focus().catch(() => {}); return l[0].navigate(new URL(to, location.href).href).catch(() => {}); })); });
