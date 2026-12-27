// A web page cannot ring by itself without a server. Three honest ways that cost nothing: an entry in the person's own calendar,
// the browser as long as Revisitly is open in some tab, and, where Revisitly is installed, the browser that wakes it once in a while.
import { store, kv } from './store.js';
import { el, button, sheet, say, saveFile } from './ui.js';
import { skyOf, world } from './scene.js';
import { itemsOf, stateOf, untilOf, forQuiet } from '../core/library.js';
import { dayOf } from '../core/schedule.js';

const two = n => String(n).padStart(2, '0'); export const clock = m => new Date(2000, 0, 1, 0, m).toLocaleTimeString([], { hour: 'numeric', minute: '2-digit' });
const HOME = () => new URL('./', location.href.split(/[?#]/)[0]).href, WORDS = ['Revisitly: who came back?', 'A few minutes, and only what is due today.'], DAYS = ['Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday', 'Sunday'], has = (days, n) => (days >> n & 1) === 1;
export const dayWords = days => days === 127 ? 'every day' : days === 31 ? 'Monday to Friday' : days === 96 ? 'at weekends' : DAYS.filter((_, n) => has(days, n)).map(d => d.slice(0, 3)).join(', ');
export const callWords = p => p.call < 0 ? 'Never' : `At ${clock(p.call)}, ${dayWords(p.days)}` + (p.by === 'calendar' ? ', by your calendar' : p.by === 'tab' ? ', while a tab is open' : '');
/** The next of these days after today at that minute, as calendars write it: local time, wherever the person is. */
const stamp = (m, days, more = 0) => { const d = new Date(); do d.setDate(d.getDate() + 1); while (!has(days, (d.getDay() + 6) % 7)); d.setHours(0, m + more, 0, 0); return `${d.getFullYear()}${two(d.getMonth() + 1)}${two(d.getDate())}T${two(d.getHours())}${two(d.getMinutes())}00`; };
const rule = days => days === 127 ? 'RRULE:FREQ=DAILY' : 'RRULE:FREQ=WEEKLY;BYDAY=' + DAYS.filter((_, n) => has(days, n)).map(d => d.slice(0, 2).toUpperCase()).join(',');
export const google = (m, days = 127) => 'https://calendar.google.com/calendar/render?' + new URLSearchParams({ action: 'TEMPLATE', text: WORDS[0], details: WORDS[1] + '\n' + HOME(), dates: `${stamp(m, days)}/${stamp(m, days, 10)}`, recur: rule(days) });
export const entry = (m, days = 127) => ['BEGIN:VCALENDAR', 'VERSION:2.0', 'PRODID:-//Revisitly//EN', 'BEGIN:VEVENT', 'UID:daily@revisitly', `DTSTAMP:${new Date().toISOString().replace(/[-:]|\.\d+/g, '')}`, `DTSTART:${stamp(m, days)}`, `DTEND:${stamp(m, days, 10)}`, rule(days), `SUMMARY:${WORDS[0]}`, `DESCRIPTION:${WORDS[1]}\\n${HOME()}`, `URL:${HOME()}`, 'BEGIN:VALARM', 'ACTION:DISPLAY', 'TRIGGER:PT0M', `DESCRIPTION:${WORDS[0]}`, 'END:VALARM', 'END:VEVENT', 'END:VCALENDAR', ''].map(l => l.replace(/(.{70})(?=.)/g, '$1\r\n ')).join('\r\n'); // no line may be longer than 75 characters

const waker = async () => { try { const r = await navigator.serviceWorker?.getRegistration(); return r?.periodicSync && 'Notification' in self && (await navigator.permissions.query({ name: 'periodic-background-sync' })).state === 'granted' ? r : null; } catch { return null; } }, tell = async what => (await navigator.serviceWorker?.getRegistration().catch(() => null))?.active?.postMessage(what);
/** What the sleeping app needs to know: when to call, when things are due, and what to ask for on quiet days. [anew]: the hour was changed, so one that is still to come counts today. */
export async function plan(anew) {
  const p = store.prefs, was = await kv.get('plan').catch(() => null); if (p.by !== 'app' && p.by !== 'tab') { if (was) { await kv.drop('plan').catch(() => {}); const r = await waker(); await r?.periodicSync.unregister('back').catch(() => {}); } return; }
  const now = new Date(), z = now.getTimezoneOffset(), day = dayOf(+now, z), seen = itemsOf(store.lib).filter(i => i.log.some(e => dayOf(e[0], z) === day)).length, last = anew ? (now.getHours() * 60 + now.getMinutes() >= p.call ? now.toDateString() : undefined) : was?.last;
  const quiet = p.quiet ? Array.from({ length: 14 }, (_, k) => [day + k, forQuiet(store.lib, +now + k * 864e5, z)]).filter(x => x[1]).map(([d, i]) => [d, i.id, i.ask || i.title || i.note.slice(0, 80)]) : [];
  await kv.put('plan', { last, seen: [day, seen], call: p.call, days: p.days, limit: p.limit, quiet, due: itemsOf(store.lib).filter(i => !i.still).map(i => stateOf(i, untilOf(store.lib, i)).due) }).catch(() => {});
}
/** As long as any tab is open, it looks at the clock once a minute. The helper behind the page decides, so ten tabs call once. */
export function watch() { setInterval(() => { const p = store.prefs; if (p.call >= 0 && (p.by === 'app' || p.by === 'tab') && self.Notification?.permission === 'granted') tell('call'); }, 60000); }
async function stop() { store.pref({ call: -1, by: '' }); await plan(); }

export async function callMe() {
  const own = await waker(), can = 'Notification' in self && !!(await navigator.serviceWorker?.getRegistration().catch(() => null)), p = store.prefs; world.sunDown = true; let at = p.call >= 0 ? p.call : 480, days = p.days, quiet = p.quiet;
  sheet('Daily reminders', close => {
    const time = el('b.cut'), sun = el('i.sun', { 'aria-hidden': 'true' }), slide = el('input', { type: 'range', min: 300, max: 1380, step: 15, value: at, 'aria-label': 'Hour of the call', oninput: () => { at = +slide.value; draw(); } }), sky = el('div.dial', null, el('i.way', { 'aria-hidden': 'true' }), sun, time, slide);
    const draw = () => { const u = (at - 300) / 1080, look = skyOf(at / 60); time.textContent = clock(at); slide.setAttribute('aria-valuetext', clock(at)); sun.style.left = 6 + u * 88 + '%'; sun.style.top = 84 - Math.sin(u * Math.PI) * 66 + '%'; sky.style.background = look.css; sky.style.color = look.ink; }; draw();
    const chip = (n, name) => el('button.chip', { type: 'button', role: 'checkbox', 'aria-checked': String(has(days, n)), 'aria-label': name, onclick: e => { const left = days ^ 1 << n; if (!left) return say('One day has to stay.'); days = left; e.currentTarget.setAttribute('aria-checked', String(has(days, n))); } }, name.slice(0, 3));
    const calm = el('button.set', { type: 'button', role: 'switch', 'aria-checked': String(quiet), onclick: () => { quiet = !quiet; calm.setAttribute('aria-checked', String(quiet)); } }, el('span.what', null, el('b', null, 'On quiet days too'), el('small', null, 'One thing you saved, when nothing came back')), el('i.flip'));
    const done = by => { store.pref({ call: at, by, days, quiet }); plan(true); close(); }, ask = async f => { if (await Notification.requestPermission() !== 'granted') return say('Your browser does not allow it. You can change that beside the address of this page. The calendar works as well.', null, '', true); await f(); };
    return [el('p.quiet', null, 'Once a day. Move the sun and choose your days.'), sky, el('div.chips.days', { role: 'group', 'aria-label': 'On these days' }, DAYS.map((name, n) => chip(n, name))), can && calm,
      own && button('Call me at my time', () => ask(async () => { await own.periodicSync.register('back', { minInterval: 6 * 3600e3 }); done('app'); say('It calls when your browser is awake, at your hour or later that day.'); }), { kind: 'main' }),
      !own && can && button('Call me while a tab is open', () => ask(() => { done('tab'); say('It calls as long as Revisitly is open in some tab.'); }), { kind: 'main' }),
      button('Put it into Google Calendar', () => { open(google(at, days), '_blank', 'noopener'); done('calendar'); }, { kind: own || can ? 'plain' : 'main' }), button('For another calendar', () => { saveFile('revisitly.ics', entry(at, days), 'text/calendar'); done('calendar'); say('Open the file, and your calendar takes it in.'); }),
      el('p.quiet', null, 'A web page cannot ring while it is closed. Your calendar can, on the same days, but it does not know whether something came back. The Android app does both.'), (p.by === 'app' || p.by === 'tab') && p.call >= 0 && button('Show me one now', () => ask(() => tell('sample'))), p.call >= 0 && button('No reminders', async () => { const by = store.prefs.by; await stop(); close(); if (by === 'calendar') say('Please delete the entry in your calendar as well.'); }, { kind: 'text' })];
  }, { onclose: () => { world.sunDown = false; } });
}
