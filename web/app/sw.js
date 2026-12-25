// Makes the app work without a connection. A new version is taken quietly on the next visit.
const NAME = 'revisitly-4', HERE = new URL('./', location).pathname, UP = new URL('../', location).pathname;
const FILES = ['', 'app.css', 'main.js', 'store.js', 'dom.js', 'ui.js', 'scene.js', 'sound.js', 'today.js', 'library.js', 'item.js', 'search.js', 'you.js', 'start.js', 'catch.js', 'visit.js', 'viewer.js', 'looks.js', 'cover.js', 'photo.js', 'rim.js', 'sync.js', 'mind.js', 'app.webmanifest'].map(f => HERE + f).concat(['base.css', 'config.json', 'fonts/commissioner.woff2', 'icons/icon.svg', 'icons/icon-192.png', 'core/library.js', 'core/schedule.js', 'core/text.js', 'core/importer.js', 'core/kinds.js', 'core/unpack.js', 'core/zip.js', 'lib/pdf/pdf.js', 'lib/pdf/pdf.worker.js', 'world/world.js', 'world/flock.js', 'world/math.js', 'world/glyph.js', 'world/bird.json', 'world/sky.json', 'world/world.glsl'].map(f => UP + f));
addEventListener('install', e => { e.waitUntil(caches.open(NAME).then(c => c.addAll(FILES.map(f => new Request(f, { cache: 'reload' })))).then(() => skipWaiting())); });
addEventListener('activate', e => e.waitUntil(caches.keys().then(ks => Promise.all(ks.filter(k => k.startsWith('revisitly-') && k !== NAME).map(k => caches.delete(k)))).then(() => clients.claim())));
addEventListener('fetch', e => {
  const u = new URL(e.request.url); if (e.request.method !== 'GET' || u.origin !== location.origin) return; const path = u.pathname === HERE || u.pathname === HERE + 'index.html' ? HERE : u.pathname; if (!FILES.includes(path)) return;
  // Fresh when there is a connection (three seconds at most), the kept copy otherwise.
  e.respondWith((async () => { const c = await caches.open(NAME), old = await c.match(path); try { const r = await fetch(path, { cache: 'no-cache', signal: AbortSignal.timeout(old ? 3000 : 20000) }); if (r.ok) { c.put(path, r.clone()); return r; } return old ?? r; } catch { return old ?? Response.error(); } })());
});
