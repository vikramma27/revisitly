// The same library on every device, through a hidden file in the person's own Google Drive. No server of ours.
// Google shows its own page for the sign-in; the short-lived key stays in this tab's memory.
import { store } from './store.js';
import { merge, read, tidy } from '../core/library.js';

const NAME = 'revisitly-library.json', API = 'https://www.googleapis.com/', SCOPE = 'openid email profile https://www.googleapis.com/auth/drive.appdata';
let conf = {}, key = null, busy = null, timer, waiting;
export const sync = {
  state: 'off', error: '',            // off, idle, working, waiting (needs a tap), error
  async load() { try { conf = await (await fetch('../config.json')).json(); } catch { conf = {}; } return this.possible; },
  get possible() { return !!(conf.googleWebClientId && conf.googleOrigins?.includes(location.origin)); },
  get on() { return !!store.prefs.email; },
  set(state, error = '') { this.state = state; this.error = error; store.tell('sync'); },

  /** Google's own page in a small window; it comes back to signed-in.html, which hands the key to this tab. */
  signIn() {
    const nonce = crypto.randomUUID(), q = new URLSearchParams({ client_id: conf.googleWebClientId, redirect_uri: new URL('signed-in.html', location.href.split(/[?#]/)[0]).href, response_type: 'token', scope: SCOPE, state: nonce, include_granted_scopes: 'true', ...(store.prefs.email ? { login_hint: store.prefs.email } : { prompt: 'select_account' }) });
    const w = window.open('https://accounts.google.com/o/oauth2/v2/auth?' + q, 'revisitly-google', 'popup,width=480,height=680'); if (!w) { this.set('error', 'The browser blocked Google’s window. Allow it for this page and try again.'); return Promise.resolve(false); }
    return new Promise(ok => { // Google cuts the tie between the two windows, so the answer comes over a channel only pages of this address can hear
      waiting?.close(); const line = waiting = new BroadcastChannel('revisitly-google'), end = r => { line.close(); ok(r); };
      line.onmessage = async e => {
        const p = new URLSearchParams(e.data); if (p.get('state') !== nonce) return; if (!p.get('access_token')) { this.set(this.on ? 'waiting' : 'off'); return end(false); }
        if (!(p.get('scope') ?? '').includes('drive.appdata')) { this.set('error', 'Google signed you in, but without the permission to keep the library. Please tick that box.'); return end(false); }
        key = { token: p.get('access_token'), until: Date.now() + (+p.get('expires_in') - 60) * 1000 };
        try { const me = await (await this.ask('oauth2/v3/userinfo')).json(); if (store.prefs.email && me.email !== store.prefs.email) store.pref({ synced: 0 }); store.pref({ email: me.email, name: me.given_name ?? me.name ?? '' }); } catch { this.set('error', 'Google did not answer. Try again in a moment.'); return end(false); }
        end(await this.now());
      };
    });
  },
  async ask(path, init = {}) { const r = await fetch(API + path, { ...init, headers: { Authorization: 'Bearer ' + key.token, ...init.headers } }); if (r.status === 401) { key = null; throw Object.assign(new Error('key'), { key: true }); } if (!r.ok) throw new Error('Google Drive answered ' + r.status); return r; },
  async find() { const r = await (await this.ask(`drive/v3/files?spaces=appDataFolder&q=${encodeURIComponent(`name='${NAME}' and trashed=false`)}&fields=files(id,version)&orderBy=createdTime`)).json(); return r.files ?? []; },

  /** Fetch, join, write back what is new. Joining loses nothing, so two devices at the same moment are harmless: the next round settles it. */
  now() { return busy ??= this.round().finally(() => busy = null); },
  async round(again = 0) {
    if (!this.on || !this.possible) return false; if (!key || key.until < Date.now()) { this.set('waiting'); return false; } if (!navigator.onLine) { this.set('idle'); return false; } this.set('working');
    try {
      const found = await this.find(); let lib = store.lib, there = null;
      for (const f of found) { const got = await (await this.ask(`drive/v3/files/${f.id}?alt=media`)).json().catch(() => null), l = got && read(got); if (l) { there = there ? merge(there, l) : l; lib = merge(lib, l, store.prefs.synced); } }
      lib = tidy(lib); const text = JSON.stringify(lib); if (JSON.stringify(sorted(lib)) !== JSON.stringify(sorted(store.lib))) store.set(merge(store.lib, lib, store.prefs.synced), 'sync');
      if (!there || JSON.stringify(sorted(there)) !== JSON.stringify(sorted(lib))) {
        if (found[0]) await this.ask(`upload/drive/v3/files/${found[0].id}?uploadType=media`, { method: 'PATCH', headers: { 'Content-Type': 'application/json' }, body: text });
        else { const b = 'revisitly' + Date.now(); await this.ask('upload/drive/v3/files?uploadType=multipart', { method: 'POST', headers: { 'Content-Type': `multipart/related; boundary=${b}` }, body: `--${b}\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n${JSON.stringify({ name: NAME, parents: ['appDataFolder'] })}\r\n--${b}\r\nContent-Type: application/json\r\n\r\n${text}\r\n--${b}--` }); }
      }
      store.pref({ synced: Date.now() }); this.set('idle'); return true;
    } catch (e) { if (e.key) { this.set('waiting'); return false; } if (again < 2) { await new Promise(r => setTimeout(r, 1500 * 4 ** again)); return this.round(again + 1); } this.set('error', e.message === 'Failed to fetch' ? 'No connection to Google right now. Your library is safe here.' : e.message + '. Your library is safe here.'); return false; }
  },
  /** Takes the copy out of Drive and gives the permission back. */
  async forget() { if (!key || key.until < Date.now()) { if (!await this.signIn()) return false; } for (const f of await this.find()) await this.ask('drive/v3/files/' + f.id, { method: 'DELETE' }); this.signOut(); return true; },
  signOut() { key = null; store.pref({ email: '', name: '', synced: 0 }); this.set('off'); },
};
const sorted = l => [Object.keys(l.topics).sort().map(k => l.topics[k]), Object.keys(l.items).sort().map(k => l.items[k])].map(a => a.map(o => Object.keys(o).sort().map(k => [k, k === 't' ? Object.entries(o.t).sort() : o[k]])));
export async function autoSync() { await sync.load(); if (sync.on) sync.set('waiting'); store.on(why => { if (['change'].includes(why) && key) { clearTimeout(timer); timer = setTimeout(() => sync.now(), 4000); } }); addEventListener('online', () => sync.now()); document.addEventListener('visibilitychange', () => { if (!document.hidden && key) sync.now(); }); store.tell('sync'); }
