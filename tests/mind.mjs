// The rules for questions that a small language model writes, tried with made-up answers. node tests/mind.mjs
import { amiss } from '../web/core/text.js'; import { mind } from '../web/app/mind.js';
let bad = 0; const is = (w, ok) => { console.log(ok ? 'ok    ' : 'WRONG ', w); if (!ok) bad++; };
is('the title again', amiss({ ask: 'Why bridges have gaps?', answer: 'The gap allows movement without bending.' }, 'Why bridges have gaps'));
is('given away', amiss({ ask: 'Why does cold slow yeast but not bacteria?', answer: 'The cold slows yeast but not bacteria, which make acid.' }, 'Sourdough at night'));
is('good stays', !amiss({ ask: 'What does the heron do during an hour?', answer: 'It waits for fish to swim back.' }, 'The heron'));
is('good stays, loan', !amiss({ ask: 'What does the text suggest about paying off a loan?', answer: 'Pay highest interest first to save money.' }, 'Paying off a loan'));
is('short answer may repeat', !amiss({ ask: 'A steel bridge or a stone one?', answer: 'Steel' }, 'Bridges'));
let said, asked, gone; globalThis.self = globalThis; globalThis.LanguageModel = { availability: async () => 'available', create: async () => ({ prompt: async t => { asked.push(t); return said[asked.length - 1]; }, destroy: () => gone++ }) };
const run = async (...a) => { said = a; asked = []; gone = 0; return mind.question({ title: 'Why bridges have gaps', note: 'A bridge is longer in summer.', gist: '', kind: 'link' }); }, B = '{"question":"Why bridges have gaps?","answer":"So they can move."}', G = '{"question":"When is a bridge longest?","answer":"In summer"}';
let q = await run(G); is('good at once: asked once', q?.answer === 'In summer' && asked.length === 1 && gone === 1);
q = await run(B, G); is('bad, then good: asked twice', q?.answer === 'In summer' && asked.length === 2 && gone === 1);
q = await run(B, B, G); is('twice bad: none, never a third time', q === null && asked.length === 2 && gone === 1);
q = await run('no json'); is('unreadable: none', q === null && gone === 1); process.exit(bad ? 1 : 0);
