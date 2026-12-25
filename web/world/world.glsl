//@ common
#version 300 es
precision highp float;
precision highp int;
uniform mat4 uView;
uniform vec3 uEye, uSunDir, uZenith, uMid, uHorizon, uHaze, uFar, uNear, uLight, uAmbient;
uniform float uGlow, uMoon, uTime, uGrain;
float hash(vec2 p){ p = fract(p * vec2(123.34, 456.21)); p += dot(p, p + 45.32); return fract(p.x * p.y); }
float noise(vec2 p){ vec2 i = floor(p), f = fract(p); f = f * f * (3. - 2. * f); return mix(mix(hash(i), hash(i + vec2(1, 0)), f.x), mix(hash(i + vec2(0, 1)), hash(i + vec2(1, 1)), f.x), f.y); }
// Fibres and tooth of the paper, in the space of the thing itself so that they do not swim.
float tooth(vec2 p){ return (noise(p * 420.) - .5) * .5 + (noise(p * vec2(90., 760.)) - .5) * .5; }
// The sky is a light box: sheets of paper with rounds cut out of them, one behind the other, and a lamp at the back.
vec3 skyColour(vec3 d){
  float e = d.y;
  vec3 c = mix(uHorizon, uMid, smoothstep(-.02, .22, e));
  c = mix(c, uZenith, smoothstep(.12, .78, e));
  float a = acos(clamp(dot(d, uSunDir), -1., 1.));
  float halo = exp(-a * 3.2) * .34 + exp(-a * 12.) * .42;
  float rings = 0.;
  for (int i = 1; i <= 4; i++){ float r = .085 * pow(float(i), 1.45) + .045; float s = (r - a) * 60.; rings += smoothstep(-.5, .5, s) * .04 - exp(-pow(max(-s, 0.) * .45, 2.)) * step(s, 0.) * .022; }
  c += uLight * (halo * uGlow * .55 + rings * uGlow);
  c = c / (1. + max(c - .9, 0.) * 1.1);
  float disc = smoothstep(.0012, -.0012, a - mix(.062, .05, uMoon));
  vec3 lamp = mix(vec3(1., .985, .94), vec3(.93, .985, .96), uMoon);
  float face = uMoon * (noise(d.xy * 42.) - .5) * .07;
  c = mix(c, lamp + face, disc * smoothstep(-.09, .02, uSunDir.y + .06));
  return c;
}
vec3 grain(vec3 c, vec2 at){ return c + (hash(at + fract(uTime) * 61.) - .5) * uGrain; }
//@ sky.vert
uniform mat4 uUnview;
out vec3 vDir;
void main(){ vec2 p = vec2(gl_VertexID == 1 ? 3. : -1., gl_VertexID == 2 ? 3. : -1.); vec4 w = uUnview * vec4(p, 1., 1.); vDir = w.xyz / w.w - uEye; gl_Position = vec4(p, .99999, 1.); }
//@ sky.frag
in vec3 vDir;
out vec4 o;
void main(){
  vec3 d = normalize(vDir), c = skyColour(d);
  float e = max(d.y, 0.);
  float band = noise(vec2(d.x * 2.2 + uTime * .004, e * 17.)) * .6 + noise(vec2(d.x * 5. - uTime * .006, e * 34. + 9.)) * .4;
  float cloud = smoothstep(.56, .8, band) * smoothstep(.03, .12, e) * smoothstep(.62, .2, e);
  c = mix(c, mix(uHorizon, uLight, .4), cloud * .2);
  o = vec4(grain(c, gl_FragCoord.xy), 1.);
}
//@ ridge.vert
layout(location=0) in vec3 aPos;
layout(location=1) in vec4 aFace;   // facet normal, own shade
layout(location=3) in vec4 aOwn;    // the paper of something known well; w: 1 is nobody's (what comes when nothing is given)
layout(location=2) in vec3 aDepth;  // how far back (0 near, 1 far), below the crest (0 crest, 1 foot), across the pleat (0 to 1)
out vec3 vW, vDepth; flat out vec4 vFace, vOwn; out float vCrest;
void main(){ vW = aPos; vOwn = aOwn; vCrest = aDepth.x < .1 ? 20. : length(aPos.xz) * .33; vFace = aFace; vDepth = aDepth; gl_Position = uView * vec4(aPos, 1.); }
//@ ridge.frag
in vec3 vW, vDepth; flat in vec4 vFace, vOwn; in float vCrest;
uniform float uLit[5];              // how much light falls on each ridge: it is spoken of
out vec4 o;
void main(){
  // A sheet of paper folded like a fan and lit from behind: every second pleat turns to the lamp.
  float back = vDepth.x, down = vDepth.y, dist = length(vW - uEye);
  vec3 base = mix(uNear, uFar, pow(back, .8)), toLamp = normalize(vec3(uSunDir.x * 1.6, .35, .55));
  float lit = dot(vFace.xyz, toLamp) - .42, side = lit * 2.2 + vFace.w * .22;
  float foot = 1. - exp(-down * mix(1.7, 2.6, back)), through = pow(max(dot(normalize(vW - uEye), uSunDir), 0.), 9.);
  vec3 c = base * (1. + side * mix(.62, .40, back));
  c += uLight * max(side, 0.) * mix(.06, .07, back) * (.4 + uGlow);
  c += uLight * through * uGlow * mix(.05, .34, back) * (1. - foot);                      // thin paper lets the lamp shine through
  const vec3 EYES = vec3(.3, .59, .11); float own = 1. - vOwn.w;                            // its colour, as light or dark as the mountain is there
  c = mix(c, min(vOwn.rgb * (dot(c, EYES) + .03) / (dot(vOwn.rgb, EYES) + .03), vec3(1.)), own * mix(.85, .6, back));
  float edge = min(vDepth.z, 1. - vDepth.z), wide = fwidth(vDepth.z);
  c *= 1. - .16 * smoothstep(wide * 2.2 + .05, 0., edge);                                  // the crease
  float px = max(fwidth(vW.y), 1e-4);                       // metres under the cut edge, metres in a pixel
  c += (uLight * .6 + uHorizon * .3) * (smoothstep(px * 2.2, 0., down * vCrest) * .34 + exp(-down * vCrest / (dist * .012)) * .10) * (.45 + .55 * uGlow);   // the cut edge of the sheet
  c = mix(c, uHaze, foot * mix(.05, .80, sqrt(back)));                                       // light lies between the sheets
  c = mix(c, uLight, .30 * uLit[int(back * 4. + .5)] * (1. - foot));
  c += tooth(vW.xy * mix(.05, .012, back)) * mix(.03, .018, back);
  o = vec4(grain(c, gl_FragCoord.xy), 1.);
}
//@ bird.vert
layout(location=0) in vec3 aSheet;  // x, z on the flat square; part: 1 wing, 2 wing tip, -1 neck, -2 tail, 0 body, 9 the flap of a long page
layout(location=1) in vec3 aBird;
layout(location=2) in vec3 aEdge;
layout(location=3) in vec4 iPos;    // where, size
layout(location=4) in vec4 iTurn;   // quaternion
layout(location=5) in vec4 iFold;   // folded 0..1, wing beat angle, tip angle, resting 0..1
layout(location=6) in vec4 iPaper;  // colour, presence (1 = here, 0 = lost in the haze)
layout(location=7) in vec2 iPrint;  // which print, -1 none; how much longer than its square the printed page is (down, or minus: across)
uniform vec2 uHinge, uTip;
uniform vec4 uFlap;                 // long page: how much longer than wide (x across, y down), how far the flap is folded behind (0 to 1), 1 = there is a flap
uniform vec4 uPlane;                // for shadows: distance of the page from the eye, 0 = no shadow; direction in which it falls; how soft
uniform vec3 uBack;
out vec3 vW, vEdge; out vec2 vSheet, vUv; flat out vec4 vPaper; flat out vec2 vPrint; out float vFold;
const float PI = 3.14159265;
vec2 rot(vec2 p, float a){ float s = sin(a), c = cos(a); return vec2(p.x * c - p.y * s, p.x * s + p.y * c); }
vec3 turn(vec4 q, vec3 v){ return v + 2. * cross(q.xyz, cross(q.xyz, v) + q.w * v); }
float part(float a, float b, float f){ return smoothstep(0., 1., clamp((f - a) / (b - a), 0., 1.)); }
float snap(float a, float b, float f){ float u = clamp((f - a) / (b - a), 0., 1.) - 1.; return 1. + u * u * (2.1 * u + 1.1); }   // a crease goes a little too far and comes back
vec2 arc(vec2 from, vec2 to, float r, float t){ // turning around a crease, never cutting the corner
  float a = atan(from.y, from.x), d = atan(to.y, to.x) - a; d -= floor(d / (2. * PI) + .5) * 2. * PI; float R = mix(length(from), length(to), r); return R * vec2(cos(a + d * t), sin(a + d * t)); }
void main(){
  float fold = iFold.x, side = sign(aBird.x), wing = max(aSheet.z, 0.);
  vec3 b = vec3(abs(aBird.x), aBird.yz); vec2 s = aSheet.xy, uv;
  if (wing > .5 && wing < 3.){
    float up = iFold.w * 1.12;                                                       // at rest the wings stand up and lean back
    if (wing > 1.5) b.xy = rot(b.xy - uTip, iFold.z * (1. - iFold.w) + iFold.w * .12) + uTip;
    b.xy = rot(b.xy - uHinge, iFold.y * (1. - iFold.w) + up) + uHinge;
    b.z -= iFold.w * .2 * wing;
  }
  vec3 p = vec3(b.x * side, b.yz);
  uv = vec2(s.y - s.x, s.y + s.x); // the page as it lies before the reader: x to the right, y up
  if (aSheet.z > 8.){ // the lower (or right) part of a long page; it turns behind the square first. aSheet.x: 0 at the crease, 1 at the end; aBird.x: along the crease
    float a = uFlap.z * PI, there = uFlap.w > .5 && fold < .004 ? 1. : 0.; bool low = uFlap.y > uFlap.x; float L = aSheet.x * max(uFlap.x, uFlap.y), out1 = L * cos(a), deep = -L * sin(a) - .006 * uFlap.z;
    vec2 f = low ? vec2(aBird.x, -1. - out1) : vec2(1. + out1, -aBird.x); uv = low ? vec2(aBird.x, -1. - L) : vec2(1. + L, -aBird.x);
    p = vec3((f.y - f.x) * .5, deep, (f.x + f.y) * .5) * there;
  } else if (fold < 1.){
    float a = part(.0, .36, fold) * 1.5, tuck = part(.26, .56, fold);
    vec3 book = vec3(abs(s.x) * cos(a), -abs(s.x) * sin(a), s.y);
    if (wing > .5) { vec2 w = uHinge + arc(book.xy - uHinge + vec2(1e-4, 0.), b.xy - uHinge, tuck, snap(.58, .97, fold)); p = vec3(w, mix(book.z, b.z, tuck)); }
    else if (aSheet.z < -.5) { // neck and tail: first drawn out long, then they snap up
      vec2 h = aSheet.z < -1.5 ? vec2(-.46, .1) : vec2(.46, .17); vec2 r = b.zy - h; float far1 = length(r) * sign(h.x), t = aSheet.z < -1.5 ? snap(.44, .7, fold) : snap(.5, .78, fold);
      vec2 straight = h + vec2(far1, -.02), z = h + arc(straight - h, r, 1., t); p = mix(book, vec3(b.x, z.y, z.x), tuck); }
    else p = mix(book, b, tuck);
    p.x *= side;
  }
  uv = uv * .5 + .5; uv = vec2(uv.x / (1. + max(-iPrint.y, 0.) * .5), 1. - (1. - uv.y) / (1. + max(iPrint.y, 0.) * .5));
  vec3 w = iPos.xyz + turn(iTurn, p * iPos.w);
  vW = w; vEdge = aEdge; vSheet = aSheet.xy; vPaper = iPaper; vFold = fold; vPrint = iPrint; vUv = vec2(uv.x, 1. - uv.y);
  if (uPlane.x > 0.){ vec3 r = w - uEye; float d = max(-dot(r, uBack), .01), high = max(uPlane.x - d, 0.); w = uEye + r * (uPlane.x / d); w += cross(uBack, vec3(0., 1., 0.)) * uPlane.y * high + vec3(0., 1., 0.) * uPlane.z * high; }
  gl_Position = uView * vec4(w, 1.);
}
//@ bird.frag
precision highp sampler2DArray;
in vec3 vW, vEdge; in vec2 vSheet, vUv; flat in vec4 vPaper; flat in vec2 vPrint; in float vFold;
uniform vec4 uPlane;
uniform vec3 uSheetInk;             // the colour of a sheet that has no print
uniform float uFace;                // which side is printed: 1 or -1
uniform sampler2DArray uPrints;
out vec4 o;
void main(){
  if (uPlane.x > 0.) { o = vec4(0., 0., 0., uPlane.w * vPaper.a); return; }
  vec3 n = normalize(cross(dFdx(vW), dFdy(vW))), v = normalize(uEye - vW); bool front = gl_FrontFacing == (uFace > 0.);
  if (dot(n, v) < 0.) n = -n;
  float tips = max(abs(vSheet.x), abs(vSheet.y)), flat1 = 1. - smoothstep(.0, .12, vFold); vec3 paper = vPaper.rgb, print = uSheetInk;
  if (vPrint.x >= 0.) { vec4 t = texture(uPrints, vec3(vUv, vPrint.x)); if (t.a < .5) discard; print = t.rgb; }
  if (front) paper = mix(vPrint.x >= 0. ? mix(print, print * paper * 1.25, .22) : mix(uSheetInk, paper, 1. - flat1), vPaper.rgb, smoothstep(-1., 1., (tips - .715) / max(fwidth(tips), 1e-4)) * smoothstep(.1, .3, vFold));  // the page itself, with corners of the topic's paper
  else paper = mix(vec3(1., .985, .95), paper, .86);
  vec3 l = normalize(uSunDir + vec3(0., .22, .1));
  float d = dot(n, l), lit = max(d, 0.), through = max(-d, 0.);
  vec3 sky = mix(uHaze, uAmbient, .5 + .5 * n.y) * .9;
  sky = mix(sky, vec3(dot(sky, vec3(.3, .55, .15))), .55) * (1. + .55 * uMoon) + .08;   // by moonlight colours stay colours
  vec3 c = paper * (sky * .84 + uLight * lit * .52) + paper * paper * uLight * through * (.32 + .55 * uGlow);
  c = c / (1. + max(c - .8, 0.));
  float dist = length(vW - uEye);
  float e = min(min(vEdge.x, vEdge.y), vEdge.z), wide = fwidth(e);
  c += (smoothstep(wide * 1.6, 0., e) * .13 - smoothstep(.09, 0., e) * .04) * smoothstep(60., 6., dist) * (1. - flat1);  // creases catch the light
  c += tooth(vSheet * .8) * .06 * smoothstep(26., 4., dist) * (1. - flat1);
  float haze = 1. - exp(-max(dist - 9., 0.) * .0085);
  c = mix(c, mix(uHaze, uHorizon, .35), clamp(haze + (1. - vPaper.a) * .78, 0., .9));
  if (front) c = mix(c, print, flat1);
  o = vec4(flat1 > .99 ? c : grain(c, gl_FragCoord.xy), 1.);
}
