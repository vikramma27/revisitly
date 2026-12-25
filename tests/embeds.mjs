// Do linked videos really play inside the app? Needs the open internet, so it runs at GitHub and only reports.   node tests/embeds.mjs folder
import { browser, serve } from '../tools/shot.mjs';
import { mkdir } from 'node:fs/promises';
const out = process.argv[2] ?? 'work/embeds'; await mkdir(out, { recursive: true }); const s = await serve('web');
await Promise.all([['youtube', 'https://www.youtube.com/watch?v=aqz-KE-bpKQ'], ['vimeo', 'https://vimeo.com/1084537']].map(async ([name, url]) => {
  const b = await browser({ size: [412, 892, 1], gpu: process.platform === 'win32', flags: ['--autoplay-policy=no-user-gesture-required', '--mute-audio'] });
  try {
    await b.go(s.url + '/revisitly/app/'); for (let k = 0; k < 60 && !await b.js('!!window.ready').catch(() => false); k++) await b.wait(200);
    await b.js(`(async () => { const { store } = await import('./store.js'), L = await import('../core/library.js'); store.pref({ started: true }); const t = store.addTopic('Films', 3), i = L.makeItem({ id: 'v', kind: 'link', url: ${JSON.stringify(url)}, title: 'A film', topic: t.id }); store.set({ ...store.lib, items: { ...store.lib.items, v: i } }); const p = (await import('./viewer.js')).player(store.item('v'), { start: 5 }); document.body.append(p.node); p.node.style.cssText = 'position:fixed;inset:0;z-index:99'; window.p = p; })()`);
    let at = 0; for (let k = 0; k < 24; k++) { await b.wait(1000); at = await b.js('p.now()'); if (at > 6.5) break; } await b.shot(`${out}/${name}.png`); const was = at; await b.js('p.seek(30)'); await b.wait(5000); at = await b.js('p.now()');
    console.log(`${name}: played to ${was.toFixed(1)} s, after jumping to 30 s it stands at ${at.toFixed(1)} s ${was > 5 && at >= 30 ? 'ok' : 'NOT AS HOPED (the service may refuse a computer centre)'}`);
  } catch (e) { console.log(name, 'stopped:', e.message); } finally { await b.close(); }
})); s.close();
