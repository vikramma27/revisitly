// How many devices use Revisitly, and nothing more. The app fetches one tiny file from the project's page on GitHub, and GitHub keeps the sum of how often each file was fetched.
// A file stands for one thing: used today, this week, this month, for the first time ever, signed in for the first time. Nothing is sent: no name, no number for this device, nothing about what was saved. What was counted already is written down only here.
import { store } from './store.js';
import { sync } from './sync.js';
import { say } from './ui.js';

const PLACES = ['vikramma27.github.io', 'revisitly-lyart.vercel.app'], AT = 'https://github.com/vikramma27/revisitly/releases/download/count/', KEY = 'revisitly-counted';
/** The day, the Monday of its week and the month, everywhere in the world by the same clock. */
export function spans(now = Date.now()) { const day = new Date(now).toISOString().slice(0, 10), d = new Date(day); return { day, week: new Date(+d - (d.getUTCDay() + 6) % 7 * 864e5).toISOString().slice(0, 10), month: day.slice(0, 7) }; }
/** What has not been counted yet on this device. */
export function due(kept, signed, now) { const want = { new: 'yes', ...(signed && { signin: 'yes' }), ...spans(now) }; return Object.entries(want).filter(([k, v]) => kept[k] !== v); }

const read = () => { try { return JSON.parse(localStorage.getItem(KEY)) ?? {}; } catch { return {}; } }, write = o => localStorage.setItem(KEY, JSON.stringify({ ...read(), ...o }));
/** Tests and copies of this app under other addresses are not counted. A test may name itself; it then has files of its own. */
const who = () => self.revisitlyCounts ?? (PLACES.includes(location.hostname) && !navigator.webdriver ? { name: 'web', wait: 20000 } : null);
const may = () => store.prefs.count && store.prefs.started && document.visibilityState === 'visible';
let busy = false;
export async function count() {
  const w = who(); if (!w || busy || !may()) return; busy = true;
  try {
    // Before the first time everybody is told, with a way out, and only then is anything fetched.
    if (!read().told) { write({ told: 1 }); if (!read().told) return; say('Revisitly counts how many devices use it. Not who you are, and nothing you save.', () => { store.pref({ count: false }); say('This browser is not counted.'); }, 'Leave me out', true); await new Promise(r => setTimeout(r, w.wait)); }
    const go = async () => { for (const [k, v] of due(read(), sync.on)) { if (!may()) return; await fetch(`${AT}${w.name}-${k}.json`, { mode: 'no-cors', cache: 'no-store', credentials: 'omit', referrerPolicy: 'no-referrer' }); write({ [k]: v }); } };
    await (navigator.locks ? navigator.locks.request(KEY, go) : go()); // two windows count as one
  } catch { /* no connection, or no memory: another time */ } finally { busy = false; }
}
export function counting() { setTimeout(count, 6000); let soon; store.on(why => { if (why === 'prefs') { clearTimeout(soon); soon = setTimeout(count, 6000); } }); document.addEventListener('visibilitychange', () => setTimeout(count, 3000)); setInterval(count, 18e5); }
