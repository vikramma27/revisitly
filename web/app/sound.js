// Sounds made on the spot from noise and a few tones: a page being folded, wings, a soft landing. No files.
import { store } from './store.js';
let a, noise; const ctx = () => { if (!a) { a = new (window.AudioContext ?? window.webkitAudioContext)(); noise = a.createBuffer(1, a.sampleRate * 1.5, a.sampleRate); const d = noise.getChannelData(0); let l = 0; for (let i = 0; i < d.length; i++) { l = l * .55 + (Math.random() * 2 - 1) * .45; d[i] = l; } } if (a.state === 'suspended') a.resume(); return a; };
function hiss(at, long, from, to, loud, q = 1.2) { const s = a.createBufferSource(), f = a.createBiquadFilter(), g = a.createGain(); s.buffer = noise; s.loop = true; f.type = 'bandpass'; f.Q.value = q; f.frequency.setValueAtTime(from, at); f.frequency.exponentialRampToValueAtTime(to, at + long); g.gain.setValueAtTime(0, at); g.gain.linearRampToValueAtTime(loud, at + long * .2); g.gain.exponentialRampToValueAtTime(.0001, at + long); s.connect(f).connect(g).connect(a.destination); s.start(at, Math.random()); s.stop(at + long + .02); }
function tone(at, f, long, loud) { for (const [k, v] of [[1, 1], [2.76, .22], [5.4, .07]]) { const o = a.createOscillator(), g = a.createGain(); o.frequency.value = f * k; g.gain.setValueAtTime(0, at); g.gain.linearRampToValueAtTime(loud * v, at + .006); g.gain.exponentialRampToValueAtTime(.0001, at + long / Math.sqrt(k)); o.connect(g).connect(a.destination); o.start(at); o.stop(at + long + .05); } }
const NOTES = [392, 440, 523.25, 587.33, 659.25, 783.99]; // a five-tone scale: any two of them sound well together
const S = {
  fold(t) { for (let i = 0; i < 5; i++) hiss(t + i * .1 + Math.random() * .03, .09 + Math.random() * .05, 2600 + i * 500, 5200 + i * 300, .16 - i * .015, .8); },
  crease(t) { hiss(t, .055 + Math.random() * .03, 3200 + Math.random() * 900, 5600, .17, .8); hiss(t + .012, .03, 1500, 900, .06, 1.4); },
  open(t) { for (let i = 0; i < 4; i++) hiss(t + .12 + i * .12, .12, 5200 - i * 600, 2400, .12, .8); },
  wings(t) { for (let i = 0; i < 6; i++) hiss(t + i * .13, .11, 420, 190, .34 * Math.exp(-i * .34), .9); },
  land(t) { hiss(t, .06, 900, 300, .12); },
  bud(t) { tone(t, NOTES[Math.floor(Math.random() * NOTES.length)], .9, .035); },
  clear(t) { tone(t, NOTES[2], 1.3, .07); tone(t + .09, NOTES[4], 1.5, .06); }, hazy(t) { tone(t, NOTES[1], 1.1, .06); }, gone(t) { tone(t, NOTES[0] / 2, 1.0, .07); },
  end(t) { [0, 2, 3, 5].forEach((n, i) => tone(t + i * .12, NOTES[n], 1.8, .05)); }, tap(t) { hiss(t, .035, 3800, 2600, .07, .7); },
};
export function play(name) { if (!store.prefs.sound) return; try { const c = ctx(); S[name]?.(c.currentTime + .01); } catch {} }
