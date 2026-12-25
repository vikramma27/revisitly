// Put into a page before anything else: its time then stands still and moves only when the camera says so. Every picture of a film is calculated in peace, however long that takes.
(() => {
  const now = performance.now.bind(performance), day = Date.now, raf = window.requestAnimationFrame.bind(window), caf = window.cancelAnimationFrame.bind(window), later = window.setTimeout.bind(window), never = window.clearTimeout.bind(window); let held = false, t = 0, born = 0, id = 1e6, seed = 20251226; const frames = new Map(), timers = new Map(), begun = new WeakMap();
  Math.random = () => { seed = seed + 0x6D2B79F5 | 0; let a = Math.imul(seed ^ seed >>> 15, 1 | seed); a = a + Math.imul(a ^ a >>> 7, 61 | a) ^ a; return ((a ^ a >>> 14) >>> 0) / 4294967296; };
  performance.now = () => held ? t : now(); const given = (() => { try { return parent !== window && parent.__date || 0; } catch { return 0; } })(), first = now(); Date.now = () => given ? given + (performance.now() - first) : held ? born + t : day();
  if (given) { const D = Date; window.Date = class extends D { constructor(...a) { if (a.length) super(...a); else super(D.now()); } }; const I = Intl.DateTimeFormat.prototype, of = Object.getOwnPropertyDescriptor(I, 'format').get; Object.defineProperty(I, 'format', { configurable: true, get() { const f = of.call(this); return x => f(x ?? D.now()); } }); }
  window.requestAnimationFrame = f => held ? (frames.set(++id, f), id) : raf(x => held ? frames.set(++id, f) : f(x)); window.cancelAnimationFrame = i => frames.delete(i) || caf(i);
  window.setTimeout = (f, ms = 0, ...a) => held ? (timers.set(++id, { at: t + Math.max(0, ms), f, a }), id) : later(f, ms, ...a); window.clearTimeout = i => timers.delete(i) || never(i);
  /** From now on time is held. */
  window.__hold = () => { t = now(); born = day() - t; held = true; seed = 7; };
  /** The next picture is dt milliseconds later. */
  window.__step = async dt => { if (!held) return;
    t += dt; for (const [i, x] of [...timers].sort((a, b) => a[1].at - b[1].at)) if (x.at <= t && timers.delete(i)) x.f(...x.a); await 0; await 0; const l = [...frames.values()]; frames.clear(); for (const f of l) f(t); await 0;
    for (const a of document.getAnimations()) { if (a.playState === 'running') a.pause(); if (!begun.has(a)) { begun.set(a, 1); a.currentTime = a.currentTime ?? 0; } const end = a.effect?.getComputedTiming().endTime ?? 0, x = (a.currentTime ?? 0) + dt; if (x >= end && isFinite(end)) a.finish(); else a.currentTime = x; }
  };
})();
