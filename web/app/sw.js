// Makes the app work without a connection. A new version is fetched quietly and used from the next visit on.
// Its name is written by tools/stamp.mjs.
const NAME = 'revisitly-41ac1711dd', HERE = new URL('./', location).pathname, UP = new URL('../', location).pathname;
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
// The daily call, where the browser wakes an installed app by itself: once a day, not before the person's hour, and only when something came back.
const shelf = (mode, f) => new Promise((ok, no) => { const r = indexedDB.open('revisitly'); r.onerror = () => no(r.error); r.onsuccess = () => { try { const t = r.result.transaction('kv', mode), q = f(t.objectStore('kv')); t.oncomplete = () => { r.result.close(); ok(q?.result); }; t.onerror = () => no(t.error); } catch (e) { no(e); } }; });
async function call() {
  const p = await shelf('readonly', s => s.get('plan')).catch(() => null), now = new Date(), day = now.toDateString(); if (!p || p.call < 0 || now.getHours() * 60 + now.getMinutes() < p.call || p.last === day) return;
  if ((await clients.matchAll({ type: 'window' })).some(c => c.visibilityState === 'visible')) return; const end = new Date(now).setHours(28, 0, 0, 0), all = p.due.filter(t => t < end).length, seen = p.seen?.[0] === Math.floor((now.getTime() - now.getTimezoneOffset() * 6e4 - 4 * 36e5) / 864e5) ? p.seen[1] : 0, n = p.limit ? Math.min(all, Math.max(0, p.limit - seen)) : all; await shelf('readwrite', s => s.put({ ...p, last: day }, 'plan')); if (!n) return;
  await registration.showNotification(n === 1 ? 'One thing came back' : `${n} things came back`, { body: n === 1 ? 'It sits on your page and waits.' : `They sit on your page and wait. About ${n + 1} minutes.`, icon: '../icons/icon-192.png', badge: '../icons/icon-192.png', tag: 'back' });
}
addEventListener('periodicsync', e => { if (e.tag === 'back') e.waitUntil(call()); });
addEventListener('notificationclick', e => { e.notification.close(); e.waitUntil(clients.matchAll({ type: 'window' }).then(l => l[0] ? l[0].focus() : clients.openWindow('./#/today'))); });
