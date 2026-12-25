// The sound of the film, made on the spot: wind, paper, wings, and two chords, one for the night and one for the sun. No files. Silent until somebody asks for it.
import { clamp, smooth } from './world/math.js';
const NIGHT = [73.42, 110, 146.83, 174.61, 220], DAY = [73.42, 146.83, 220, 277.18, 329.63, 440];

export class Noise {
  constructor() { this.on = false; }
  get able() { return !!(window.AudioContext ?? window.webkitAudioContext); }
  /** Has to be called by a touch: browsers allow sound only then. */
  switch(on) {
    this.on = on; if (!on) { if (this.a) { this.all.gain.setTargetAtTime(0, this.a.currentTime, .15); setTimeout(() => this.on || this.a.suspend(), 700); } return; } if (!this.a) this.build(); this.a.resume(); this.all.gain.setTargetAtTime(.9, this.a.currentTime, .4);
  }
  build() {
    const a = this.a = new (window.AudioContext ?? window.webkitAudioContext)(), all = this.all = a.createGain(), press = a.createDynamicsCompressor(); all.gain.value = 0; all.connect(press).connect(a.destination);
    const n = this.hiss = a.createBuffer(1, a.sampleRate * 3, a.sampleRate), d = n.getChannelData(0); let l = 0; for (let i = 0; i < d.length; i++) { l = l * .86 + (Math.random() * 2 - 1) * .14; d[i] = l * 3; } for (let i = 0; i < 4000; i++) d[i] = d[i] * i / 4000 + d[d.length - 4000 + i] * (1 - i / 4000);
    this.wind = [[260, .7], [900, 1.6]].map(([hz, q]) => { const s = a.createBufferSource(), f = a.createBiquadFilter(), g = a.createGain(); s.buffer = n; s.loop = true; s.loopEnd = 3 - 4000 / a.sampleRate; f.type = 'bandpass'; f.frequency.value = hz; f.Q.value = q; g.gain.value = 0; s.connect(f).connect(g).connect(all); s.start(0, Math.random() * 2); return { f, g }; });
    this.pads = [NIGHT, DAY].map((tones, k) => { const g = a.createGain(), f = a.createBiquadFilter(); g.gain.value = 0; f.type = 'lowpass'; f.frequency.value = k ? 1100 : 620; f.connect(g).connect(all); tones.forEach((hz, i) => { for (const off of [-1.6, 1.9]) { const o = a.createOscillator(), v = a.createGain(), slow = a.createOscillator(), deep = a.createGain(); o.type = i < 2 ? 'triangle' : 'sine'; o.frequency.value = hz; o.detune.value = off * (2 + i); v.gain.value = .5 / (i + 2); slow.frequency.value = .05 + i * .023; deep.gain.value = .12 / (i + 2); slow.connect(deep).connect(v.gain); o.connect(v).connect(f); o.start(); slow.start(); } }); return { g, f }; });
  }
  /** Sixty times a second: where the film is decides how the wind blows and which chord stands. s below 0: the film is not to be seen. */
  air(dt, s) {
    if (!this.a || !this.on) return; const t = this.a.currentTime, seen = s >= 0, storm = smooth(1.1, 2.9, s) * (1 - smooth(3, 3.25, s)), fly = smooth(5, 5.7, s) * (1 - smooth(8.2, 9, s) * .6), gust = .75 + .25 * Math.sin(t * 1.3) * Math.sin(t * .47 + 1), to = (p, v, k = .25) => p.setTargetAtTime(v, t, k);
    to(this.wind[0].g.gain, seen ? (.05 + storm * .50 + fly * .22) * gust : 0); to(this.wind[0].f.frequency, 220 + storm * 420 + fly * 260 * gust); to(this.wind[1].g.gain, seen ? (storm * .20 + fly * .10) * gust : 0); to(this.wind[1].f.frequency, 700 + storm * 1300 * gust + fly * 500);
    const sun = smooth(4.2, 4.75, s) * (1 - smooth(6.9, 7.6, s)) + smooth(8.1, 8.7, s), night = clamp(1 - sun) * (1 - storm * .5); to(this.pads[0].g.gain, seen ? night * .10 : 0, .8); to(this.pads[1].g.gain, seen ? sun * .13 : 0, .7); to(this.pads[1].f.frequency, 500 + sun * 1100, 1);
  }
  /** One short sound: a crease, a wing beat, a soft landing. */
  play(name) {
    if (!this.a || !this.on) return; const a = this.a, t = a.currentTime + .01, one = (at, long, from, to, loud, q) => { const s = a.createBufferSource(), f = a.createBiquadFilter(), g = a.createGain(); s.buffer = this.hiss; f.type = 'bandpass'; f.Q.value = q; f.frequency.setValueAtTime(from, at); f.frequency.exponentialRampToValueAtTime(to, at + long); g.gain.setValueAtTime(0, at); g.gain.linearRampToValueAtTime(loud, at + long * .2); g.gain.exponentialRampToValueAtTime(.0001, at + long); s.connect(f).connect(g).connect(this.all); s.start(at, Math.random() * 2); s.stop(at + long + .05); };
    if (name === 'crease') { one(t, .07, 3000 + Math.random() * 900, 5600, .7, .8); one(t + .02, .04, 1500, 900, .3, 1.3); } else if (name === 'wings') for (let i = 0; i < 6; i++) one(t + i * .13, .12, 420, 190, 1.1 * Math.exp(-i * .3), .9); else one(t, .16, 700, 220, .5, .9);
  }
}
