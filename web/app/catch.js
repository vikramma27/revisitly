// Saving in seconds: paste or write, the topic is guessed, done. The page folds and flies.
import { store, files, newId } from './store.js';
import { el, icon, bird, button, sheet, say, grow, inDays, quiet, dateOf } from './ui.js';
import { world, sameBirds, sitOn } from './scene.js';
import { play } from './sound.js';
import { topicsOf, itemsOf } from '../core/library.js';
import { shared, titleFrom, guessTopic, pageKey, keywords, sort, videoId } from '../core/text.js';
import { DAY } from '../core/schedule.js';

let lastTopic = '';
/** What another page or app hands over in the address: ?url=…&title=…&text=… (share sheet, bookmark button). */
export function catchFromAddress() { const q = new URLSearchParams(location.search || location.hash.split('?')[1] || ''); if (!['url', 'text', 'title'].some(k => q.get(k))) return null; const s = shared([q.get('url'), q.get('text')].filter(Boolean).join(' ')); history.replaceState(null, '', location.pathname + '#/today'); return { text: s.url || s.rest, title: q.get('title') ?? '', note: s.url ? s.rest.replace(q.get('title') ?? '\0', '').trim() : '' }; }

export function catchIt({ text = '', title = '', note = '', topic = '', file = null } = {}) {
  let chosen = topic, byHand = !!topic, back = 1, blob = file, ownTitle = title, titleByHand = !!title;
  sheet('Save', (close, page) => {
    const main = el('textarea.main', { rows: 1, placeholder: 'Paste a link or write a thought', value: text, 'aria-label': 'Link or thought', autofocus: true, oninput: () => { grow(main); look(); }, onkeydown: e => { if (e.key === 'Enter' && !e.shiftKey && (shared(main.value).url || e.ctrlKey || e.metaKey)) { e.preventDefault(); save(); } } });
    const name = el('input', { type: 'text', placeholder: 'Title', 'aria-label': 'Title', value: ownTitle, oninput: () => { ownTitle = name.value; titleByHand = true; look(true); } }), known = el('p.hint'), extra = el('textarea', { rows: 1, placeholder: 'Why keep it? One line helps you later.', 'aria-label': 'Your note', value: note, oninput: () => grow(extra) });
    const titled = el('label.field', { hidden: true }, el('span', null, 'Title'), name), why = el('label.field', null, el('span', null, 'Your note'), extra), chips = el('div.chips', { role: 'radiogroup', 'aria-label': 'Topic' });
    const pick = el('input', { type: 'file', class: 'sr', tabindex: -1, 'aria-hidden': 'true', onchange: () => { const f = pick.files[0]; if (!f) return; blob = f; main.value = ''; ownTitle = name.value = f.name.replace(/\.\w{1,5}$/, ''); titleByHand = true; main.hidden = true; filed.replaceChildren(icon('file'), el('b', null, f.name), el('small', null, 'stays in this browser')); filed.hidden = false; look(); } }), filed = el('p.filed', { hidden: true });
    const go = button('Fold it and let it fly', () => save(), { kind: 'main' });
    const when = el('div.chips.when', { role: 'radiogroup', 'aria-label': 'When it comes back' }), date = el('input', { type: 'date', class: 'sr', tabindex: -1, 'aria-hidden': 'true', onchange: () => { if (date.valueAsNumber) { back = { on: new Date(date.value + 'T09:00').getTime() }; drawWhen(); } } });
    const drawWhen = () => when.replaceChildren(...[[1, 'Tomorrow'], [3, 'In 3 days'], [7, 'In a week']].map(([n, l]) => chip(l, back === n, () => { back = n; drawWhen(); })), chip(back.on ? dateOf(back.on) : 'On a day …', !!back.on, () => { date.min = new Date(Date.now() + DAY).toISOString().slice(0, 10); try { date.showPicker(); } catch { date.classList.remove('sr'); date.focus(); } }), chip('Just keep it', back === 0, () => { back = 0; drawWhen(); }), date);
    const chip = (label, on, f, sign) => el('button.chip', { type: 'button', role: 'radio', 'aria-checked': String(on), onclick: f }, sign, label);
    const drawTopics = guess => { const all = topicsOf(store.lib); chips.replaceChildren(...all.map(t => chip(t.name, t.id === chosen, () => { chosen = t.id; byHand = true; drawTopics(); }, bird(t.paper, 'sit', 20))), chip('New topic', false, newTopic, icon('plus', 18))); if (guess) chips.querySelector('[aria-checked=true]')?.scrollIntoView({ block: 'nearest', inline: 'center' }); };
    const newTopic = () => { const f = el('form.inline', { onsubmit: e => { e.preventDefault(); if (!i.value.trim()) return i.focus(); chosen = store.addTopic(i.value).id; byHand = true; drawTopics(true); } }, i0(), button('Add', null, { type: 'submit' })), i = f.querySelector('input'); chips.replaceChildren(f); i.focus(); }; const i0 = () => el('input', { type: 'text', placeholder: 'Name of the topic', 'aria-label': 'Name of the topic', maxLength: 80, enterKeyHint: 'done' });
    let doubled = null;
    function look(keep) {
      const s = shared(main.value), all = itemsOf(store.lib); titled.hidden = !(s.url || blob); doubled = s.url ? all.find(i => i.url && pageKey(i.url) === pageKey(s.url)) : null;
      if (s.url && !titleByHand && !keep) name.value = ownTitle = s.rest || titleFrom(s.url);
      known.replaceChildren(...(doubled ? ['You already have this: ', el('b', null, doubled.title), '. Saving again brings it back sooner.'] : s.url && videoId(s.url) ? ['A video. ', 'Give it a title you will recognise.'] : [])); known.hidden = !known.childNodes.length;
      if (!byHand) { const g = guessTopic([ownTitle, s.rest, s.url, extra.value].join(' '), topicsOf(store.lib), all) || lastTopic; const t = store.topic(g) ? g : topicsOf(store.lib)[0]?.id ?? ''; if (t !== chosen) { chosen = t; drawTopics(true); } }
      go.disabled = !(main.value.trim() || blob);
    }
    async function save() {
      const raw = main.value.trim(); if (!raw && !blob) return main.focus(); const s = blob ? { url: '', rest: '' } : shared(raw), now = Date.now(); if (!store.topic(chosen)) chosen = store.addTopic(topicsOf(store.lib)[0] ? 'Unsorted' : 'My first topic').id; lastTopic = chosen;
      const due = back.on ?? (back > 0 ? now + back * DAY : 0), rect = page.getBoundingClientRect(); let id;
      if (doubled) { id = doubled.id; store.edit(id, { returnAt: due || now + DAY, still: back === 0, note: [doubled.note, extra.value.trim()].filter(Boolean).join('\n') }); }
      else {
        const o = { id: newId(now), at: now, topic: chosen, returnAt: back === 1 ? 0 : due, still: back === 0 };
        if (blob) { try { await files.put(o.id, blob); } catch { say('The browser has no room for this file.'); return; } Object.assign(o, { kind: 'file', title: ownTitle || blob.name, file: blob.name, note: extra.value.trim() }); }
        else if (s.url) Object.assign(o, { kind: 'link', url: s.url, title: name.value.trim() || titleFrom(s.url), note: extra.value.trim() });
        else { const [first, ...rest] = raw.split('\n'); const long = first.length > 90; Object.assign(o, { kind: 'note', title: long ? first.slice(0, first.lastIndexOf(' ', 84) > 30 ? first.lastIndexOf(' ', 84) : 84) + ' …' : first, note: long || rest.join('').trim() ? raw + (extra.value.trim() ? '\n\n' + extra.value.trim() : '') : extra.value.trim() }); }
        id = store.addItem(o).id;
      }
      const words = back === 0 ? 'Kept in ' + store.topic(chosen).name + '.' : 'Comes back ' + inDays(Math.round((due - now) / DAY), due) + '.';
      const veil = page.parentElement; veil.classList.add('folding'); sameBirds([id]); const h = Math.min(rect.height, innerHeight * .8, rect.width * 1.3), fly = back !== 0 && !world.none; play('fold'); setTimeout(() => play('wings'), 640);
      if (fly) { await new Promise(r => setTimeout(r, quiet() ? 0 : 90)); page.style.visibility = 'hidden'; world.fold({ x: rect.x, y: rect.y, w: rect.width, h }, id); } close();
      setTimeout(() => say(words, () => { if (doubled) { store.edit(id, { returnAt: doubled.returnAt, still: doubled.still, note: doubled.note }); } else store.edit(id, { del: Date.now() }); }), fly && !quiet() ? 700 : 0); store.tell('saved');
    }
    if (!topicsOf(store.lib).length) chosen = ''; drawTopics(); drawWhen(); look(); setTimeout(() => { grow(main); grow(extra); }); if (blob) { pick.dispatchEvent(new Event('change')); }
    return [el('div.catch-main', null, main, filed), known, titled, el('div.field', null, el('span', null, 'Topic'), chips), why, el('div.field', null, el('span', null, 'Comes back'), when), el('div.row-of', null, go, el('button.round', { type: 'button', 'aria-label': 'Add a file', title: 'Add a file', onclick: () => pick.click() }, icon('file')), pick)];
  });
}
