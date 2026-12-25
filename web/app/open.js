import { store, files } from './store.js';
import { say } from './ui.js';
import { sort } from '../core/kinds.js';
export const kindName = i => ({ video: 'the video', pdf: 'the PDF', audio: 'the recording', page: 'the page', file: 'the file' })[sort(i)] ?? 'it';
export async function openThing(i) {
  if (i.url) { window.open(i.url, '_blank', 'noopener,noreferrer'); return; }
  const w = window.open('', '_blank'), b = await files.get(i.id).catch(() => null); if (!b) { w?.close(); say('This file is on the device you saved it with. Only its name and your notes travel.'); return; }
  // Only kinds a browser shows safely are opened here; everything else is handed over as a download.
  const url = URL.createObjectURL(b); if (/^(application\/pdf|image\/(png|jpe?g|gif|webp|avif)|text\/plain|audio\/|video\/)/.test(b.type) && w) w.location = url; else { w?.close(); const a = document.createElement('a'); a.href = url; a.download = i.file; a.click(); } setTimeout(() => URL.revokeObjectURL(url), 60000);
}
