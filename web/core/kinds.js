// What a thing is: a page, a video, a PDF, a table, a picture ... The same in Kotlin: core/Kinds.kt.
import { videoId } from './text.js';

const BY_END = {
  picture: 'jpg jpeg png gif webp avif bmp svg heic heif jfif', video: 'mp4 m4v webm mov mkv 3gp ogv avi', audio: 'mp3 m4a aac wav ogg oga opus flac weba amr', pdf: 'pdf',
  table: 'xlsx xlsm xltx ods csv tsv tab xls', words: 'docx docm dotx odt doc rtf', slides: 'pptx pptm ppsx odp ppt', book: 'epub', text: 'txt md markdown log json xml yaml yml ini srt vtt html htm tex js ts py java kt c cpp h cs go rs rb php sql sh css',
};
const ENDS = new Map(Object.entries(BY_END).flatMap(([k, l]) => l.split(' ').map(e => [e, k])));
/** Old or foreign formats that are kept and handed on, but not opened here. */
const CLOSED = new Set('xls doc ppt rtf heic heif avi mkv tif tiff'.split(' '));
export const endOf = name => (name ?? '').match(/\.([a-z0-9]{1,8})$/i)?.[1].toLowerCase() ?? '';
export const canOpen = name => { const e = endOf(name); return ENDS.has(e) && !CLOSED.has(e); };
export function kindOfFile(name, mime = '') {
  const k = ENDS.get(endOf(name)); if (k) return k;
  return /^image\//.test(mime) ? 'picture' : /^video\//.test(mime) ? 'video' : /^audio\//.test(mime) ? 'audio' : mime === 'application/pdf' ? 'pdf' : /spreadsheet|ms-excel|csv/.test(mime) ? 'table' : /wordprocessing|msword|opendocument\.text/.test(mime) ? 'words' : /presentation|powerpoint/.test(mime) ? 'slides' : /epub/.test(mime) ? 'book' : /^text\//.test(mime) ? 'text' : 'file';
}
/** Places on the web that have a face of their own. [who, kind, what the address looks like] */
const PLACES = [
  ['YouTube', 'video', /^https?:\/\/((www|m|music)\.)?(youtube\.com|youtu\.be)\//], ['Vimeo', 'video', /^https?:\/\/(www\.|player\.)?vimeo\.com\/(video\/)?\d+/], ['TED', 'video', /^https?:\/\/(www\.)?ted\.com\/talks\//], ['Instagram', 'post', /^https?:\/\/(www\.)?instagram\.com\//], ['TikTok', 'video', /^https?:\/\/((www|vm|m)\.)?tiktok\.com\//], ['X', 'post', /^https?:\/\/((www|mobile)\.)?(x|twitter)\.com\//], ['Facebook', 'post', /^https?:\/\/((www|m)\.)?(facebook\.com|fb\.watch)\//],
  ['Reddit', 'post', /^https?:\/\/((www|old|new)\.)?(reddit\.com|redd\.it)\//], ['LinkedIn', 'post', /^https?:\/\/([a-z]+\.)?linkedin\.com\//], ['Spotify', 'audio', /^https?:\/\/open\.spotify\.com\//], ['SoundCloud', 'audio', /^https?:\/\/(www\.|m\.)?soundcloud\.com\//], ['Apple Podcasts', 'audio', /^https?:\/\/podcasts\.apple\.com\//], ['Wikipedia', 'page', /^https?:\/\/[a-z-]+\.(m\.)?wikipedia\.org\/wiki\//], ['GitHub', 'page', /^https?:\/\/github\.com\/[^/]+\/[^/]+/], ['arXiv', 'page', /^https?:\/\/arxiv\.org\/abs\//],
];
export const placeOf = url => PLACES.find(p => p[2].test(url ?? ''))?.[0] ?? '';
/** The kind of any saved thing: page video audio picture pdf table words slides book text post thought file. */
export function sort(item) {
  if (item.kind === 'note') return 'thought'; if (item.kind === 'file') return kindOfFile(item.file);
  const u = item.url ?? ''; if (videoId(u)) return 'video'; const p = PLACES.find(x => x[2].test(u)); if (p) return p[1] === 'video' && p[0] === 'YouTube' ? 'page' : p[1];
  if (/arxiv\.org\/pdf\//.test(u)) return 'pdf'; const k = ENDS.get(endOf(u.replace(/[?#].*$/, '').replace(/^https?:\/\/[^/]*\/?/, '/'))); return k && !['text', 'book'].includes(k) ? k : 'page';
}
export const NAMES = { page: ['page', 'pages'], video: ['video', 'videos'], audio: ['recording', 'recordings'], picture: ['picture', 'pictures'], pdf: ['PDF', 'PDFs'], table: ['spreadsheet', 'spreadsheets'], words: ['document', 'documents'], slides: ['presentation', 'presentations'], book: ['book', 'books'], text: ['text file', 'text files'], post: ['post', 'posts'], thought: ['thought', 'thoughts'], file: ['file', 'files'] };
export const sizeOf = n => n < 1000 ? n + ' bytes' : n < 1e6 ? Math.round(n / 1000) + ' KB' : n < 1e9 ? (n / 1e6).toFixed(n < 1e7 ? 1 : 0) + ' MB' : (n / 1e9).toFixed(1) + ' GB';
export const clockOf = s => { s = Math.max(0, Math.floor(s)); const h = Math.floor(s / 3600), m = Math.floor(s / 60) % 60; return (h ? h + ':' + String(m).padStart(2, '0') : m) + ':' + String(s % 60).padStart(2, '0'); };
