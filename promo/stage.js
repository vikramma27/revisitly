// The stage: a film says what is to be seen at second t; the camera (camera.mjs) asks for one picture after the other.
import * as kit from './kit.js'; const q = new URLSearchParams(location.search), name = q.get('film'), k = devicePixelRatio, { default: film } = await import(`./films/${name}.js`);
const told = await fetch('/promo/voice/words.json').then(r => r.json()).catch(() => ({})); await kit.voices(); await document.fonts.ready;
const S = { ink: new kit.Ink(document.querySelector('#ink'), k), top: new kit.Ink(document.querySelector('#top'), k), dom: document.querySelector('#dom'), t: 0 }; S.L = film.gaps ? kit.say(told[name], film.gaps) : []; await film.setup?.(S);
/** The next picture, dt seconds later. show false: only time passes. */
window.__next = async (dt, show = true, n = 2) => { for (let i = 0; i < n; i++) { S.t += dt / n; const w = film.step?.(S, S.t, dt / n); if (w?.then) await w; if (S.world && !S.freeze) { S.world.alone = 0; S.world.calm = 1; S.world.lastTouch = S.world.time; S.world.asleep = false; S.world.step(dt / n); } } if (!show) return; const x = S.ink.clear(), y = S.top.clear(); film.draw(S, S.t, x, y); if (S.world && !S.hideWorld) S.world.draw(); };
window.__secs = typeof film.secs === 'function' ? film.secs(S.L) : film.secs; window.__ready = true;
