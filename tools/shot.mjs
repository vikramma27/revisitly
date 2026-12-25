// Looks at a web page in a hidden browser: no window, own temporary profile, no packages needed (Node 22+).
//   node tools/shot.mjs <plan.json>      or      node tools/shot.mjs <url> <out.png> [width height scale]
// A plan: { "size":[412,892,2], "root":"web", "dark":false, "still":false, "steps":[ {"go":"/app/"}, {"wait":800}, {"js":"..."}, {"shot":"a.png"}, {"tap":[x,y]}, {"type":"text"}, {"key":"Enter"} ] }
import { spawn } from 'node:child_process';
import { createServer } from 'node:http';
import { readFile, writeFile, mkdtemp, rm, mkdir, stat } from 'node:fs/promises';
import { existsSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join, dirname, extname, resolve } from 'node:path';

const TYPES = { '.html': 'text/html; charset=utf-8', '.js': 'text/javascript', '.mjs': 'text/javascript', '.css': 'text/css', '.json': 'application/json', '.webmanifest': 'application/manifest+json', '.svg': 'image/svg+xml', '.png': 'image/png', '.webp': 'image/webp', '.woff2': 'font/woff2', '.glsl': 'text/plain', '.ttf': 'font/ttf', '.mp4': 'video/mp4', '.webm': 'video/webm', '.pdf': 'application/pdf', '.m4a': 'audio/mp4', '.mjs': 'text/javascript' };

/** Download managers on a PC take such files out of the air, even from a hidden browser: a window pops up for the person, and the page gets nothing. So they are never sent. Tests choose them from the disk instead (step `files`). */
const CAUGHT = /\.(pdf|docx?|xls[xm]?|pptx?|od[tsp]|epub|zip|rar|7z|gz|apk|exe|msi|mp[34]|m4[av]|webm|weba|mkv|mov|avi|ogg|opus|wav|flac|aac)$/i;
export async function serve(root, port = 0) {
  const base = resolve(root), host = {};
  const server = createServer(async (req, res) => {
    try {
      let p = decodeURIComponent(new URL(req.url, 'http://x').pathname);
      p = p.replace(/^\/revisitly(?=\/)/, ''); // the same address as on GitHub Pages
      let f = join(base, p);
      if (!f.startsWith(base)) throw 0;
      if ((await stat(f)).isDirectory()) f = join(f, 'index.html');
      if (CAUGHT.test(f)) throw 0;
      let body = await readFile(f); if (host.change) body = host.change(p, body); // a test may pretend that a new version is online
      res.writeHead(200, { 'content-type': TYPES[extname(f)] ?? 'application/octet-stream', 'cache-control': 'no-store' }).end(body);
    } catch { res.writeHead(404).end('not here'); }
  });
  await new Promise(r => server.listen(port, '127.0.0.1', r));
  return Object.assign(host, { url: `http://localhost:${server.address().port}`, close: () => server.close() });
}

const BROWSERS = [process.env.BROWSER, 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe', 'C:/Program Files/Google/Chrome/Application/chrome.exe', '/usr/bin/google-chrome', '/usr/bin/chromium', '/usr/bin/microsoft-edge'];

export async function browser({ size = [412, 892, 2], dark = false, still = false, gpu = true, touch = true, flags = [] } = {}) {
  const exe = BROWSERS.find(b => b && existsSync(b));
  if (!exe) throw new Error('No browser found');
  const dir = await mkdtemp(join(tmpdir(), 'rv-'));
  const args = ['--headless=new', '--remote-debugging-port=0', `--user-data-dir=${dir}`, '--no-first-run', '--no-default-browser-check', '--mute-audio', '--hide-scrollbars', '--disable-extensions', '--disable-background-networking', '--force-color-profile=srgb', `--window-size=${size[0]},${size[1]}`, '--enable-unsafe-swiftshader', ...flags];
  if (!gpu) args.push('--use-angle=swiftshader');
  if (process.platform === 'linux') args.push('--no-sandbox');
  const child = spawn(exe, [...args, 'about:blank'], { windowsHide: true, stdio: ['ignore', 'ignore', 'pipe'] });
  const ws = await new Promise((ok, no) => {
    let s = ''; const t = setTimeout(() => no(new Error('The browser did not start: ' + s.slice(-400))), 30000);
    child.stderr.on('data', d => { s += d; const m = s.match(/ws:\/\/\S+/); if (m) { clearTimeout(t); ok(m[0]); } });
  });
  const sock = new WebSocket(ws); await new Promise(r => sock.onopen = r);
  let id = 0; const open = new Map(), logs = [], hooks = [], asked = []; // asked: what the page asked in a window of the browser itself ("Leave site?"); it is answered with yes, or everything after it would wait forever
  sock.onmessage = e => {
    const m = JSON.parse(e.data);
    if (m.id) { const p = open.get(m.id); open.delete(m.id); if (!p) return; m.error ? p.no(new Error(m.error.message)) : p.ok(m.result); return; }
    if (m.method === 'Runtime.consoleAPICalled') logs.push(`[${m.params.type}] ` + m.params.args.map(a => a.value ?? a.description ?? '').join(' '));
    if (m.method === 'Runtime.exceptionThrown') logs.push('[ERROR] ' + (m.params.exceptionDetails.exception?.description ?? m.params.exceptionDetails.text));
    if (m.method === 'Log.entryAdded' && m.params.entry.level === 'error') logs.push(`[log] ${m.params.entry.text} ${m.params.entry.url ?? ''}`);
    if (m.method === 'Page.javascriptDialogOpening') { asked.push(m.params.type); sock.send(JSON.stringify({ id: ++id, method: 'Page.handleJavaScriptDialog', params: { accept: true }, sessionId: m.sessionId })); }
    hooks.forEach(h => h(m));
  };
  const send = (method, params = {}, sessionId) => new Promise((ok, no) => { open.set(++id, { ok, no }); sock.send(JSON.stringify({ id, method, params, sessionId })); });
  const { targetId } = await send('Target.createTarget', { url: 'about:blank' });
  const { sessionId } = await send('Target.attachToTarget', { targetId, flatten: true });
  const S = (m, p) => send(m, p, sessionId);
  await Promise.all(['Page.enable', 'Runtime.enable', 'Log.enable', 'Network.enable'].map(m => S(m)));
  const resize = ([w, h, s = 1]) => S('Emulation.setDeviceMetricsOverride', { width: w, height: h, deviceScaleFactor: s, mobile: touch && w < 700 });
  await resize(size);
  if (touch && size[0] < 700) await S('Emulation.setTouchEmulationEnabled', { enabled: true });
  await S('Emulation.setEmulatedMedia', { features: [{ name: 'prefers-color-scheme', value: dark ? 'dark' : 'light' }, { name: 'prefers-reduced-motion', value: still ? 'reduce' : 'no-preference' }] });
  const wait = ms => new Promise(r => setTimeout(r, ms));
  const js = async (expression) => {
    const r = await S('Runtime.evaluate', { expression, awaitPromise: true, returnByValue: true, userGesture: true });
    if (r.exceptionDetails) throw new Error(r.exceptionDetails.exception?.description ?? r.exceptionDetails.text);
    return r.result.value;
  };
  return {
    logs, asked, S, js, wait, resize, hooks,
    /** Chooses files in an <input type=file>, as a person would. */
    files: async (selector, paths) => { const { result } = await S('Runtime.evaluate', { expression: `document.querySelector(${JSON.stringify(selector)})` }); await S('DOM.setFileInputFiles', { files: paths.map(p => resolve(p)), objectId: result.objectId }); },
    go: async url => { const done = new Promise(r => { const h = m => { if (m.method === 'Page.loadEventFired') { hooks.splice(hooks.indexOf(h), 1); r(); } }; hooks.push(h); }); await S('Page.navigate', { url }); let t; await Promise.race([done, new Promise(r => t = setTimeout(r, 15000))]); clearTimeout(t); },
    shot: async (file, clip) => { await mkdir(dirname(resolve(file)), { recursive: true }); const { data } = await S('Page.captureScreenshot', { format: file.endsWith('.jpg') ? 'jpeg' : 'png', quality: file.endsWith('.jpg') ? 86 : undefined, clip: clip ? { x: clip[0], y: clip[1], width: clip[2], height: clip[3], scale: 1 } : undefined }); await writeFile(file, Buffer.from(data, 'base64')); },
    tap: async (x, y) => { const a = { x, y, button: 'left', clickCount: 1 }; await S('Input.dispatchMouseEvent', { type: 'mouseMoved', x, y }); await S('Input.dispatchMouseEvent', { type: 'mousePressed', ...a }); await S('Input.dispatchMouseEvent', { type: 'mouseReleased', ...a }); },
    type: text => S('Input.insertText', { text }),
    key: async (key, mods = 0) => { const codes = { Enter: 13, Escape: 27, Tab: 9, Backspace: 8, ArrowDown: 40, ArrowUp: 38 }; const p = { key, code: key.length === 1 ? 'Key' + key.toUpperCase() : key, windowsVirtualKeyCode: codes[key] ?? key.toUpperCase().charCodeAt(0), modifiers: mods, text: key === 'Enter' ? '\r' : key.length === 1 && !mods ? key : undefined }; await S('Input.dispatchKeyEvent', { type: 'keyDown', ...p }); await S('Input.dispatchKeyEvent', { type: 'keyUp', ...p, text: undefined }); },
    close: async () => { try { await send('Browser.close'); } catch {} child.kill(); await wait(400); await rm(dir, { recursive: true, force: true, maxRetries: 5, retryDelay: 200 }).catch(() => {}); },
  };
}

export async function play(plan) {
  const s = plan.url ? null : await serve(plan.root ?? 'web');
  const b = await browser(plan);
  const got = [];
  try {
    for (const step of plan.steps) {
      if (step.go) await b.go(step.go.startsWith('http') ? step.go : s.url + '/revisitly' + step.go);
      if (step.size) await b.resize(step.size);
      if (step.file) await b.js(await readFile(step.file, 'utf8'));
      if (step.js) { const v = await b.js(step.js); if (v !== undefined && v !== null) got.push(v); }
      if (step.click) { const p = await b.js(`(()=>{const e=${step.click.startsWith('text=') ? `[...document.querySelectorAll('button,a,[role=button],label,summary')].filter(e=>e.getClientRects().length).find(e=>(e.getAttribute('aria-label')||e.innerText).trim().startsWith(${JSON.stringify(step.click.slice(5))}))` : `document.querySelector(${JSON.stringify(step.click)})`};if(!e)return null;e.scrollIntoView({block:'nearest'});const r=e.getBoundingClientRect();return [r.x+r.width/2,r.y+r.height/2]})()`); if (!p) throw new Error('Not on the page: ' + step.click); await b.tap(...p); }
      if (step.files) await b.files(...step.files);
      if (step.tap) await b.tap(...step.tap);
      if (step.focus) await b.js(`document.querySelector(${JSON.stringify(step.focus)}).focus()`);
      if (step.type) await b.type(step.type);
      if (step.key) await b.key(step.key);
      if (step.wait) await b.wait(step.wait);
      if (step.shot) await b.shot(step.shot, step.clip);
    }
  } catch (e) { b.logs.push('[plan] ' + e.message); process.exitCode = 1; await b.shot(join(plan.out ?? 'work/shots', 'FAIL.png')).catch(() => {}); }
  await b.close(); s?.close();
  return { got, logs: b.logs };
}

if (process.argv[1] && resolve(process.argv[1]) === resolve(new URL(import.meta.url).pathname.replace(/^\/([A-Z]:)/i, '$1'))) {
  const [a, out, w, h, scale] = process.argv.slice(2);
  const plan = a.endsWith('.json') ? JSON.parse(await readFile(a, 'utf8')) : { url: a, size: [+(w ?? 1280), +(h ?? 800), +(scale ?? 1)], steps: [{ go: a }, { wait: 1200 }, { shot: out }] };
  const r = await play(plan);
  if (r.got.length) console.log(JSON.stringify(r.got, null, 1));
  if (r.logs.length) console.log(r.logs.slice(0, 40).join('\n'));
}
