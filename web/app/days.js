// When it comes back: the bird is set down on the ridge of that day. The same choice wherever a day is chosen.
import { el, bird } from './ui.js';
import { play } from './sound.js';
import { DAY } from '../core/schedule.js';

/** Four folded mountains, each farther away than the one before it, and flat ground. */
function land() { const N = 'http://www.w3.org/2000/svg', s = document.createElementNS(N, 'svg'); s.setAttribute('viewBox', '0 0 500 128'); s.setAttribute('preserveAspectRatio', 'none'); s.setAttribute('aria-hidden', 'true'); const put = (d, c) => { const p = document.createElementNS(N, 'path'); p.setAttribute('d', d); p.setAttribute('class', c); s.append(p); }; for (const [k, y] of [[3, 34], [2, 49], [1, 64], [0, 80]]) { const x = 50 + 100 * k, w = 104 - k * 6; put(`M${x - w} 128L${x - w * .45} ${y + 22}L${x} ${y}L${x - 14} 128z`, 'm' + k + ' lit'); put(`M${x - 14} 128L${x} ${y}L${x + w * .5} ${y + 26}L${x + w} 128z`, 'm' + k); } return s; }
const DAYS = [[1, 'Tomorrow', 'Tomorrow', 66], [3, 'In 3 days', '3 days', 50], [7, 'In a week', 'A week', 35], ['on', 'Pick a day', 'Pick a day', 20], [0, 'Just keep it', 'Just keep it', 92]];
/** back: days from now, 0: it stays, { on }: a date. paper: what the bird is folded from. The node has .back and .draw(). */
export function ridgeDays({ back = 1, paper = () => 0, onpick } = {}) {
  const perch = el('span.set-down', { 'aria-hidden': 'true' }), date = el('input', { type: 'date', class: 'sr', tabindex: -1, 'aria-hidden': 'true', onchange: () => { if (date.valueAsNumber) set({ on: new Date(date.value + 'T09:00').getTime() }); } });
  const set = v => { box.back = v; box.draw(); onpick?.(v); }, when = el('div.ridge-days', { role: 'radiogroup', 'aria-label': 'When it comes back' }, land(), perch, DAYS.map(([v, label, short]) => el('button', { type: 'button', role: 'radio', 'aria-label': label, onclick: () => { if (v === 'on') { { const t = new Date(Date.now() + DAY); date.min = new Date(t - t.getTimezoneOffset() * 6e4).toISOString().slice(0, 10); } try { date.showPicker(); } catch { date.classList.remove('sr'); date.focus(); } } else { play('tap'); set(v); } } }, el('span', null, short)))), box = el('div', null, when, date);
  box.back = back; box.draw = () => { const b = box.back, at = b.on ? 3 : DAYS.findIndex(d => d[0] === b); when.querySelectorAll('button').forEach((n, k) => { n.setAttribute('aria-checked', String(k === at)); if (k === 3) n.firstChild.textContent = b.on ? new Intl.DateTimeFormat(undefined, { day: 'numeric', month: 'short' }).format(b.on) : 'Pick a day'; }); perch.hidden = at < 0; if (at < 0) return; perch.style.setProperty('--k', at); perch.style.setProperty('--y', DAYS[at][3]); perch.replaceChildren(bird(paper(), at === 4 ? 'flat' : 'fly', 40)); }; box.draw(); return box;
}
