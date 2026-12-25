// A web page cannot ring by itself without a server. Two honest ways that cost nothing: an entry in the person's own calendar,
// and, where Revisitly is installed, the browser that wakes it once in a while.
import { store, kv } from './store.js';
import { el, button, sheet, say, saveFile } from './ui.js';
import { skyOf, world } from './scene.js';
import { itemsOf, stateOf, untilOf } from '../core/library.js';
import { dayOf } from '../core/schedule.js';

const two = n => String(n).padStart(2, '0'); export const clock = m => new Date(2000, 0, 1, 0, m).toLocaleTimeString([], { hour: 'numeric', minute: '2-digit' });
const HOME = () => new URL('./', location.href.split(/[?#]/)[0]).href, WORDS = ['Revisitly: who came back?', 'A few minutes, and only what is due today.'];
/** Tomorrow at that minute of the day, as calendars write it: local time, wherever the person is. */
const stamp = (m, more = 0) => { const d = new Date(); d.setDate(d.getDate() + 1); d.setHours(0, m + more, 0, 0); return `${d.getFullYear()}${two(d.getMonth() + 1)}${two(d.getDate())}T${two(d.getHours())}${two(d.getMinutes())}00`; };
export const google = m => 'https://calendar.google.com/calendar/render?' + new URLSearchParams({ action: 'TEMPLATE', text: WORDS[0], details: WORDS[1] + '\n' + HOME(), dates: `${stamp(m)}/${stamp(m, 10)}`, recur: 'RRULE:FREQ=DAILY' });
export const entry = m => ['BEGIN:VCALENDAR', 'VERSION:2.0', 'PRODID:-//Revisitly//EN', 'BEGIN:VEVENT', 'UID:daily@revisitly', `DTSTAMP:${new Date().toISOString().replace(/[-:]|\.\d+/g, '')}`, `DTSTART:${stamp(m)}`, `DTEND:${stamp(m, 10)}`, 'RRULE:FREQ=DAILY', `SUMMARY:${WORDS[0]}`, `DESCRIPTION:${WORDS[1]}\\n${HOME()}`, `URL:${HOME()}`, 'BEGIN:VALARM', 'ACTION:DISPLAY', 'TRIGGER:PT0M', `DESCRIPTION:${WORDS[0]}`, 'END:VALARM', 'END:VEVENT', 'END:VCALENDAR', ''].map(l => l.replace(/(.{70})(?=.)/g, '$1\r\n ')).join('\r\n'); // no line may be longer than 75 characters

const waker = async () => { try { const r = await navigator.serviceWorker?.getRegistration(); return r?.periodicSync && 'Notification' in self && (await navigator.permissions.query({ name: 'periodic-background-sync' })).state === 'granted' ? r : null; } catch { return null; } };
/** What the sleeping app needs to know: when to call, and when things are due. */
export async function plan() {
  const p = store.prefs, was = await kv.get('plan').catch(() => null); if (p.by !== 'app') { if (was) { await kv.drop('plan').catch(() => {}); const r = await waker(); await r?.periodicSync.unregister('back').catch(() => {}); } return; }
  const z = new Date().getTimezoneOffset(), day = dayOf(Date.now(), z), seen = itemsOf(store.lib).filter(i => i.log.some(e => dayOf(e[0], z) === day)).length; await kv.put('plan', { last: was?.last, seen: [day, seen], call: p.call, limit: p.limit, due: itemsOf(store.lib).filter(i => !i.still).map(i => stateOf(i, untilOf(store.lib, i)).due) }).catch(() => {});
}
async function stop() { store.pref({ call: -1, by: '' }); await plan(); }

export async function callMe() {
  const own = await waker(); world.sunDown = true; let at = store.prefs.call >= 0 ? store.prefs.call : 480;
  sheet('When may it call?', close => {
    const time = el('b.cut'), sun = el('i.sun', { 'aria-hidden': 'true' }), slide = el('input', { type: 'range', min: 300, max: 1380, step: 15, value: at, 'aria-label': 'Hour of the call', oninput: () => { at = +slide.value; draw(); } }), sky = el('div.dial', null, el('i.way', { 'aria-hidden': 'true' }), sun, time, slide);
    const draw = () => { const u = (at - 300) / 1080, look = skyOf(at / 60); time.textContent = clock(at); slide.setAttribute('aria-valuetext', clock(at)); sun.style.left = 6 + u * 88 + '%'; sun.style.top = 84 - Math.sin(u * Math.PI) * 66 + '%'; sky.style.background = look.css; sky.style.color = look.ink; }; draw();
    const done = by => { store.pref({ call: at, by }); plan(); close(); };
    return [el('p.quiet', null, 'Once a day. Move the sun.'), sky,
      own && button(`Call me at my time`, async () => { if (await Notification.requestPermission() !== 'granted') return say('Your browser does not allow it. The calendar works as well.'); await own.periodicSync.register('back', { minInterval: 6 * 3600e3 }); done('app'); say('It calls once a day, when something came back and your browser is awake.'); }, { kind: 'main' }),
      button('Put it into Google Calendar', () => { open(google(at), '_blank', 'noopener'); done('calendar'); }, { kind: own ? 'plain' : 'main' }), button('For another calendar', () => { saveFile('revisitly.ics', entry(at), 'text/calendar'); done('calendar'); say('Open the file, and your calendar takes it in.'); }),
      el('p.quiet', null, own ? 'It only calls when something came back.' : 'A web page cannot ring by itself. Your calendar can, and it stays yours. The Android app calls on its own, and only when something came back.'), store.prefs.call >= 0 && button('Do not call', async () => { const by = store.prefs.by; await stop(); close(); if (by === 'calendar') say('Please delete the entry in your calendar as well.'); }, { kind: 'text' })];
  }, { onclose: () => { world.sunDown = false; } });
}
