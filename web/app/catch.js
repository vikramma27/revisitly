// Saving in seconds: paste, write, choose, record or drop it. The topic is guessed, the cover forms while you look, the page folds and flies.
import { store, files, newId } from './store.js';
import { el, icon, bird, button, sheet, say, grow, inDays, quiet, dateOf, count } from './ui.js';
import { world, sameBirds, daysTo } from './scene.js';
import { play } from './sound.js';
import { topicsOf, itemsOf, makeItem, ridgeOf } from '../core/library.js';
import { shared, titleFrom, guessTopic, pageKey } from '../core/text.js';
import { sort, NAMES, sizeOf, placeOf } from '../core/kinds.js';
import { DAY } from '../core/schedule.js';
import { gather, adopt, fromPage, pictureOf, cover, ready } from './looks.js';
import { faces } from './photo.js';
import { ridgeDays } from './days.js';
import { paint, SHEET } from './cover.js';

let lastTopic = '', handed = null;
/** A moment as it can stand in the name of a file: 25 Dec 9.23 pm */
const spoken = d => `${d.toLocaleDateString([], { day: 'numeric', month: 'short' })} ${d.toLocaleTimeString([], { hour: 'numeric', minute: '2-digit' }).replace(/:/g, '.')}`.replace(/\s+/g, ' ').replace(/[\\/:*?"<>|]/g, '-');
/** What another page or app hands over in the address: ?url=…&title=…&text=… (share sheet, bookmark button). */
export function catchFromAddress() { const q = new URLSearchParams(location.search || location.hash.split('?')[1] || ''); if (!['url', 'text', 'title'].some(k => q.get(k))) return null; const s = shared([q.get('url'), q.get('text')].filter(Boolean).join(' ')); if (q.get('whole') && window.opener) askForPage(); history.replaceState(null, '', location.pathname + '#/today'); return { text: s.url || s.rest, title: q.get('title') ?? '', note: s.url ? s.rest.replace(q.get('title') ?? '\0', '').trim() : '' }; }
/** The bookmark button can hand over the whole page, so that it stays even when the site is gone. */
function askForPage() { handed = new Promise(ok => { const hear = e => { const d = e.data; if (e.source !== window.opener || d?.revisitly !== 'page' || typeof d.html !== 'string') return; removeEventListener('message', hear); ok(fromPage({ html: d.html.slice(0, 4e6), title: String(d.title ?? '').slice(0, 300), by: String(d.by ?? '').slice(0, 120), about: String(d.about ?? '').slice(0, 600), picture: d.picture instanceof Blob && d.picture.size < 2e7 ? d.picture : null })); }; addEventListener('message', hear); setTimeout(() => ok(null), 8000); window.opener.postMessage('revisitly-ready', '*'); }); }

const withWords = (note, more) => !more || note.includes(more) ? note : note ? more + '\n' + note : more;
/** What was begun and not saved: it is there again when the sheet opens the next time. */
let aside = null;
/** An earlier choice of the day is put back as it was. One that was over by the last look does not count any more. */
export const dayBefore = i => ({ returnAt: i.returnAt && (i.t.returnAt ?? i.at) > Math.max(0, ...i.log.map(e => e[0])) ? i.returnAt : 0, still: i.still });
/** Makes the thing and keeps its file. L: what was already found out about it. */
export async function keep({ text = '', blob = null, title = '', note = '', topic, due = 0, still = false, L = null, late = null }) {
  const now = Date.now(), raw = text.trim(), s = blob ? { url: '', rest: '' } : shared(raw), o = { id: newId(now), at: now, topic, returnAt: due, still, note: note.trim() };
  if (blob) { await files.put(o.id, blob); Object.assign(o, { kind: 'file', title: title || blob.name.replace(/\.\w{1,5}$/, ''), file: blob.name }); }
  else if (s.url) { const t = title.trim() || L?.title || (s.rest.length <= 120 && s.rest) || titleFrom(s.url); Object.assign(o, { kind: 'link', url: s.url, title: t, note: withWords(o.note, t.includes(s.rest) ? '' : s.rest) }); } // what somebody wrote beside a link is never dropped
  else { const [first, ...rest] = raw.split('\n'), long = first.length > 90; Object.assign(o, { kind: 'note', title: long ? first.slice(0, first.lastIndexOf(' ', 84) > 30 ? first.lastIndexOf(' ', 84) : 84) + ' …' : first, note: long || rest.join('').trim() ? raw + (note.trim() ? '\n\n' + note.trim() : '') : note.trim() }); }
  const i = store.addItem(o), has = async L => { await adopt(i.id, L).catch(() => {}); const more = {}; if (L.secs) more.mins = Math.max(1, Math.round(L.secs / 60)); if (L.by) more.by = L.by.slice(0, 120); if (L.about) more.gist = L.about.slice(0, 600); if (Object.keys(more).length) store.edit(i.id, more); };
  // A page that is handed over may still be on its way when somebody saves: then its text follows, instead of being lost.
  if (L && !L.why) await has(L); else if (late) late.then(x => x && !x.why ? store.item(i.id) && has(x) : gather(i, blob)).catch(() => {}); else gather(i, blob).catch(() => {}); return store.item(i.id);
}

/** The small sheet somebody has just written on comes to the middle, grows, folds and flies. */
async function raise(from, id, page) {
  const r = from.getBoundingClientRect(), side = Math.min(page.width - 48, 400, innerHeight * .56), x = page.x + (page.width - side) / 2, y = Math.max(20, (innerHeight - side) * .42), c = cover(store.item(id), side); Object.assign(c.style, { position: 'fixed', left: x + 'px', top: y + 'px', width: side + 'px', height: side + 'px', zIndex: 30, transformOrigin: '0 0', boxShadow: '0 18px 50px rgb(4 20 24 / .34)' });
  await Promise.race([ready(id).then(() => c.ready), new Promise(ok => setTimeout(ok, 220))]); document.body.append(c); faces.set(id, c); const k = r.width / side, cut = Math.max(0, 1 - r.height / r.width);
  return async () => { if (!quiet()) await c.animate([{ transform: `translate(${r.x - x}px, ${r.y - y}px) scale(${k})`, clipPath: `inset(0 0 ${cut * 100}% 0)` }, { transform: 'none', clipPath: 'inset(0 0 0 0)' }], { duration: 340, easing: 'cubic-bezier(.3, .7, .2, 1)' }).finished.catch(() => {}); const flown = world.fold({ x, y, w: side, h: side }, id, { how: 'off', onstep: k => { if (k >= 0 && k < 5) play('crease'); if (k === 6) play('wings'); } }); requestAnimationFrame(() => requestAnimationFrame(() => c.remove())); setTimeout(() => faces.delete(id), 900); return flown; };
}

export function catchIt(given = {}) {
  const left = !given.text && !given.file && !given.all && aside; aside = null; const { text = '', title = '', note = '', topic = '', file = null, all = null } = left || given;
  let done = false, started = false; const files0 = all ?? (file ? [file] : []);
  let chosen = topic, byHand = !!topic, blobs = files0, ownTitle = title, titleByHand = !!title, L = null, late = null, seen = '', turn = 0, keepIt = null, rec = null, typed = !!title;
  const S = sheet('Save', (close, page) => {
    const main = el('textarea.main', { rows: 1, placeholder: 'Paste a link or write a thought', value: text, 'aria-label': 'Link or thought', autofocus: true, oninput: () => { grow(main); look(); }, onkeydown: e => { if (e.key === 'Enter' && !e.shiftKey && (shared(main.value).url || e.ctrlKey || e.metaKey)) { e.preventDefault(); save(); } }, onpaste: e => { const f = [...e.clipboardData.files]; if (f.length) { e.preventDefault(); take(f); } } });
    const name = el('input', { type: 'text', placeholder: 'Title', 'aria-label': 'Title', value: ownTitle, oninput: () => { ownTitle = name.value; titleByHand = typed = true; look(true); } }), known = el('p.hint'), extra = el('textarea', { rows: 1, placeholder: 'One line helps you later', 'aria-label': 'Why keep it?', value: note, oninput: () => grow(extra) });
    const face = el('canvas.face', { 'aria-hidden': 'true', width: 300, height: 300 }), chips = el('div.chips.one-line', { role: 'radiogroup', 'aria-label': 'Topic' }), pick = el('input', { type: 'file', class: 'sr', tabindex: -1, multiple: true, 'aria-hidden': 'true', id: 'pick-file', onchange: () => take([...pick.files]) }), snap = el('input', { type: 'file', class: 'sr', tabindex: -1, accept: 'image/*,video/*', multiple: true, 'aria-hidden': 'true', onchange: () => take([...snap.files]) });
    const go = button('Fold it and let it fly', () => save(), { kind: 'main' }), voice = el('button.source', { type: 'button', onclick: record }, icon('mic'), el('span', null, 'Voice'));
    const sources = el('div.sources', null, el('button.source', { type: 'button', onclick: () => snap.click() }, icon('photo'), el('span', null, 'Photo')), el('button.source', { type: 'button', onclick: () => pick.click() }, icon('file'), el('span', null, 'File')), voice, navigator.clipboard?.readText ? el('button.source', { type: 'button', onclick: async () => { try { const t = await navigator.clipboard.readText(); if (t.trim()) { const f = blobs.length ? extra : main; f.value = [f.value.trim(), t.trim()].filter(Boolean).join('\n'); grow(f); look(); } else say('There is no text to paste.'); } catch { main.focus(); say('This browser wants you to paste by hand.'); } } }, icon('paste'), el('span', null, 'Paste')) : null, pick, snap);
    const chip = (label, on, f, sign) => el('button.chip', { type: 'button', role: 'radio', 'aria-checked': String(on), onclick: f }, sign, label);
    const paper = () => store.topic(chosen)?.paper ?? 0, tone = () => { for (let k = 0; k < 8; k++) page.classList.toggle('p' + k, k === paper()); drawFace(); when.draw(); };
    const when = ridgeDays({ paper: () => paper() });
    const drawTopics = guess => { const list = topicsOf(store.lib); chips.replaceChildren(...list.map(t => chip(t.name, t.id === chosen, () => { chosen = t.id; byHand = true; drawTopics(); }, bird(t.paper, 'sit', 20))), chip('New topic', false, newTopic, icon('plus', 18))); tone(); if (guess) chips.querySelector('[aria-checked=true]')?.scrollIntoView({ block: 'nearest', inline: 'center' }); };
    const newTopic = () => { const i = el('input', { type: 'text', placeholder: 'Name of the topic', 'aria-label': 'Name of the topic', maxLength: 80, enterKeyHint: 'done' }); chips.replaceChildren(el('form.inline', { onsubmit: e => { e.preventDefault(); if (!i.value.trim()) return i.focus(); chosen = store.addTopic(i.value).id; byHand = true; drawTopics(true); } }, i, button('Add', null, { type: 'submit' }))); i.focus(); };
    const draft = () => { const s = shared(main.value); return makeItem({ id: 'draft', topic: chosen, ...(blobs[0] ? { kind: 'file', file: blobs[0].name, title: ownTitle || blobs[0].name } : s.url ? { kind: 'link', url: s.url, title: name.value || L?.title || titleFrom(s.url) } : { kind: 'note', title: main.value.trim() || 'A thought, a link, a file …' }) }); };
    async function drawFace() { const i = draft(), x = face.getContext('2d'), mine = ++turn; const img = L?.cover ? await createImageBitmap(L.cover).catch(() => null) : null; if (mine !== turn) return; paint(x, 300, i, L ?? {}, { paper: paper(), img }); face.classList.toggle('empty', !(main.value.trim() || blobs.length)); img?.close(); }
    const come = () => { face.classList.remove('come'); void face.offsetWidth; face.classList.add('come'); };
    let doubled = null, wait, put = '';
    /** Words that have no place above any more go down to the reason. */
    const beside = words => { if (!words || extra.value.includes(words)) return; extra.value = extra.value === put ? words : [words, extra.value.trim()].filter(Boolean).join('\n'); put = words; grow(extra); };
    const empty = () => { blobs = []; ownTitle = name.value = ''; titleByHand = typed = false; seen = ''; L = null; main.hidden = false; look(); main.focus(); };
    /** Finds out what it is, while the person is still writing. */
    function find() { const s = shared(main.value), key = blobs[0] ? blobs[0].name + blobs[0].size : s.url; if (key === seen) return; seen = key; L = late = null; if (!key) return; const i = { ...draft(), id: 'new' + key }; const job = handed && s.url ? handed.then(x => x ?? gather(i, null, { store: false })) : gather(i, blobs[0], { store: false }); if (handed && s.url) late = job; handed = null; job.then(x => { if (seen !== key || !x) return; L = x; if (x.title && x.title.length < 160 && (!titleByHand || (!typed && (sort(i) === 'book' || /^[a-z]{0,8}[-_ ]?[\d][-_.\d ()a-f]{4,}$/i.test(name.value))))) { ownTitle = name.value = x.title.slice(0, 300); } const said = shared(main.value).rest; if (said && !name.value.includes(said)) beside(said); drawFace(); come(); look(true); }).catch(() => {}); }
    const small = (words, f) => el('button.text', { type: 'button', onclick: f }, words), out = () => small(blobs.length > 1 ? 'Take them out' : 'Take it out', empty);
    function look(keepTitle) {
      const s = shared(main.value), items = itemsOf(store.lib), one = blobs[0]; name.hidden = !(s.url || one) || blobs.length > 1; main.hidden = !!one; doubled = s.url ? items.find(i => i.url && pageKey(i.url) === pageKey(s.url)) : null;
      if (s.url && !titleByHand && !keepTitle && seen !== s.url) name.value = ownTitle = (s.rest.length <= 120 && s.rest) || titleFrom(s.url);
      known.replaceChildren(...(doubled ? ['You already have this: ', el('b', null, doubled.title), '. Saving again brings it back sooner.'] : blobs.length > 1 ? [`${blobs.length} files, each becomes a bird of its own. `, out()] : one ? [`${NAMES[sort(draft())][0].replace(/^./, c => c.toUpperCase())}, ${sizeOf(one.size)}. It stays in this browser. `, out()] : left && !started ? ['Where you left off. ', small('Start afresh', () => { started = true; main.value = extra.value = ''; empty(); })] : [])); known.hidden = !known.childNodes.length; page.querySelector('.catch')?.classList.toggle('thing', !!(s.url || one));
      if (!byHand) { const g = guessTopic([ownTitle, s.rest, s.url, extra.value, L?.text?.slice(0, 600)].join(' '), topicsOf(store.lib), items) || lastTopic, t = store.topic(g) ? g : topicsOf(store.lib)[0]?.id ?? ''; if (t !== chosen) { chosen = t; drawTopics(true); } }
      go.disabled = !(main.value.trim() || one); clearTimeout(wait); wait = setTimeout(find, one ? 0 : 350); drawFace();
    }
    function take(list) { if (!list.length) return; beside(main.value.trim()); main.value = ''; blobs = [...blobs, ...list.filter(f => !blobs.includes(f))]; ownTitle = name.value = blobs[0].name.replace(/\.\w{1,5}$/, ''); titleByHand = !/^(image|img|dsc|screenshot|vid|recording)?[-_ \d]*$/i.test(ownTitle); play('tap'); look(true); go.focus({ preventScroll: true }); }
    async function record() { if (rec) return rec.stop(); let m; try { m = await navigator.mediaDevices.getUserMedia({ audio: true }); } catch { return say('Revisitly may not use the microphone. You can allow it in the browser.'); } const parts = [], type = ['audio/webm;codecs=opus', 'audio/mp4', 'audio/ogg'].find(t => MediaRecorder.isTypeSupported(t)), from = Date.now(); rec = new MediaRecorder(m, { mimeType: type }); const label = voice.querySelector('span'), tick = setInterval(() => { const s = Math.floor((Date.now() - from) / 1000); label.textContent = `${Math.floor(s / 60)}:${String(s % 60).padStart(2, '0')}`; if (s > 3600) rec.stop(); }, 250); voice.classList.add('live'); voice.replaceChild(icon('stop'), voice.firstChild); voice.setAttribute('aria-label', 'Stop recording');
      rec.ondataavailable = e => parts.push(e.data); rec.onstop = () => { clearInterval(tick); m.getTracks().forEach(t => t.stop()); rec = null; voice.classList.remove('live'); voice.removeAttribute('aria-label'); voice.replaceChild(icon('mic'), voice.firstChild); label.textContent = 'Voice'; const end = /mp4/.test(type) ? 'm4a' : /ogg/.test(type) ? 'ogg' : 'weba'; const f = new File(parts, `Voice note ${spoken(new Date())}.${end}`, { type: type.split(';')[0] }); if (!page.isConnected) { aside = { ...aside, all: [...(aside?.all ?? []), f] }; return offer('The recording is kept, but not saved yet.'); } take([f]); }; rec.start(500); }
    async function save() {
      if (rec) { rec.stop(); return; } const raw = main.value.trim(); if (!raw && !blobs.length) return main.focus(); if (handed && !blobs.length) { clearTimeout(wait); find(); } const now = Date.now(); if (!store.topic(chosen)) chosen = store.addTopic(topicsOf(store.lib)[0] ? 'Unsorted' : 'My first topic').id; lastTopic = chosen; go.disabled = true;
      const back = when.back, due = back.on ?? (back > 0 ? now + back * DAY : 0), at = back === 1 ? 0 : due, still = back === 0, rect = page.getBoundingClientRect(), ids = [], was = doubled && { ...doubled };
      if (doubled) { store.edit(doubled.id, { returnAt: due || now + DAY, still, note: [doubled.note, extra.value.trim()].filter(Boolean).join('\n') }); ids.push(doubled.id); }
      else try { for (const b of blobs.length ? blobs : [null]) ids.push((await keep({ text: raw, blob: b, title: b && blobs.length > 1 ? '' : name.value, note: extra.value, topic: chosen, due: at, still, L: b === (blobs[0] ?? null) ? L : null, late: b ? null : late })).id); } catch { blobs = blobs.slice(ids.length); go.disabled = false; look(true); return say(ids.length ? `${count(ids.length, 'file')} saved. There is no room in the browser for the next one.` : 'The browser has no room for this file.'); }
      const words = (ids.length > 1 ? count(ids.length, 'thing') + ' ' : '') + (still ? (ids.length > 1 ? 'kept in ' : 'Kept in ') + store.topic(chosen).name + '.' : (ids.length > 1 ? 'come back ' : 'Comes back ') + inDays(Math.round((due - now) / DAY), due) + '.');
      done = true; const veil = page.parentElement, fly = !still && !world.none; sameBirds(ids);
      if (fly) { const lift = await raise(face.getClientRects().length ? face : page.querySelector('.catch-side'), ids[0], rect); veil.classList.add('folding'); close(); lift(); } else { play('fold'); close(); }
      setTimeout(() => say(store.broken ? 'It is here, but not kept yet: the browser has no room.' : words, () => { if (was) store.edit(was.id, { ...dayBefore(was), note: was.note }); else ids.forEach(id => store.edit(id, { del: Date.now() })); }), fly && !quiet() ? 1500 : 0); store.tell('saved');
    }
    if (!topicsOf(store.lib).length) chosen = ''; drawTopics(); setTimeout(() => { grow(main); grow(extra); }); if (left) { byHand = left.byHand; look(true); } else if (blobs.length) { const l = blobs; blobs = []; take(l); } else look();
    keepIt = () => ({ text: main.value, title: titleByHand ? name.value : '', note: extra.value, topic: chosen, byHand, all: blobs });
    return [el('div.catch', null, face, el('div.catch-side', null, main, name, known)), sources, el('div.field', null, el('span', null, 'Topic'), chips), el('label.field', null, el('span', null, 'Why keep it?'), extra), el('div.field', null, el('span', null, 'Comes back'), when), el('div.go-on', null, go)];
  }, { onclose: () => { removeEventListener('beforeunload', guard); if (done) return rec?.stop(); const d = keepIt?.(), live = !!rec; if (d && (d.text.trim() || d.note.trim() || d.all.length) || live) aside = d; if (live) rec.stop(); else if (aside) offer('Not saved. It waits here for you.'); } });
  addEventListener('beforeunload', guard); return S;
  function guard(e) { const d = keepIt?.(); if (rec || d?.text.trim() || d?.all.length) e.preventDefault(); }
}
const offer = words => say(words, () => catchIt(), 'Go on');
