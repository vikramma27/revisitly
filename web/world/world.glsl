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
  float disc = smoothstep(.0035, -.0035, a - mix(.062, .05, uMoon));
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
  o = vec4(grain(c + tooth(gl_FragCoord.xy / 900.) * .012, gl_FragCoord.xy), 1.);
}
//@ ridge.vert
layout(location=0) in vec3 aPos;
layout(location=1) in vec4 aFace;   // facet normal, own shade
layout(location=2) in vec3 aDepth;  // how far back (0 near, 1 far), height within the ridge, sway
out vec3 vW; flat out vec4 vFace; out vec3 vDepth;
void main(){ vW = aPos; vFace = aFace; vDepth = aDepth; gl_Position = uView * vec4(aPos, 1.); }
//@ ridge.frag
in vec3 vW; flat in vec4 vFace; in vec3 vDepth;
out vec4 o;
void main(){
  float back = vDepth.x;
  vec3 base = mix(uNear, uFar, pow(back, .72));
  float lit = dot(vFace.xyz, normalize(uSunDir + vec3(0., .35, .25)));
  float through = pow(max(dot(normalize(vW - uEye), uSunDir), 0.), 6.);
  vec3 c = base * (1. + lit * mix(.34, .16, back) + vFace.w * mix(.16, .07, back));
  c += uLight * (max(lit, 0.) * mix(.05, .09, back) + through * uGlow * mix(.03, .2, back));
  c = mix(c, uHaze, smoothstep(.0, 1., vDepth.y) * mix(.18, .82, back));           // mist lies in the valleys
  c += tooth(vW.xy * mix(.05, .012, back)) * mix(.035, .02, back);
  o = vec4(grain(c, gl_FragCoord.xy), 1.);
}
//@ bird.vert
layout(location=0) in vec3 aSheet;  // x, z on the flat square; wing
layout(location=1) in vec3 aBird;
layout(location=2) in vec3 aEdge;
layout(location=3) in vec4 iPos;    // where, size
layout(location=4) in vec4 iTurn;   // quaternion
layout(location=5) in vec4 iFold;   // folded 0..1, wing beat angle, tip angle, resting 0..1
layout(location=6) in vec4 iPaper;  // colour, presence (1 = here, 0 = lost in the haze)
uniform vec2 uCard, uHinge, uTip;   // sheet: half width and height of the card it was, 0 = a square
out vec3 vW, vEdge; out vec2 vSheet; flat out vec4 vPaper; out float vFold;
vec2 rot(vec2 p, float a){ float s = sin(a), c = cos(a); return vec2(p.x * c - p.y * s, p.x * s + p.y * c); }
vec3 turn(vec4 q, vec3 v){ return v + 2. * cross(q.xyz, cross(q.xyz, v) + q.w * v); }
void main(){
  float fold = iFold.x, side = sign(aBird.x), wing = aSheet.z;
  vec3 b = vec3(abs(aBird.x), aBird.yz);
  if (wing > .5){
    float up = iFold.w * 1.12;                                                       // at rest the wings stand up and lean back
    if (wing > 1.5) b.xy = rot(b.xy - uTip, iFold.z * (1. - iFold.w) + iFold.w * .12) + uTip;
    b.xy = rot(b.xy - uHinge, iFold.y * (1. - iFold.w) + up) + uHinge;
    b.z -= iFold.w * .2 * wing;
  }
  b.x *= side;
  float half1 = smoothstep(0., .5, fold), rest = smoothstep(.3 + .1 * min(wing, 1.), 1., fold);
  // First the sheet closes like a book over its diagonal, then the corners find their places.
  float a = half1 * 1.32;
  vec2 s = aSheet.xy;
  if (uCard.x > 0.){                                                                 // a card is a square that was pulled long
    vec2 q = vec2(s.x + s.y, s.y - s.x); q *= mix(uCard / max(uCard.x, .0001), vec2(1.), smoothstep(0., .45, fold)); s = vec2(q.x - q.y, q.x + q.y) * .5;
  }
  vec3 book = vec3(s.x * cos(a), -abs(s.x) * sin(a) + half1 * .25, s.y);
  vec3 p = mix(book, b, rest);
  p.y += sin(fold * 3.14159) * .12 * wing;
  vec3 w = iPos.xyz + turn(iTurn, p * iPos.w);
  vW = w; vEdge = aEdge; vSheet = aSheet.xy; vPaper = iPaper; vFold = fold;
  gl_Position = uView * vec4(w, 1.);
}
//@ bird.frag
in vec3 vW, vEdge; in vec2 vSheet; flat in vec4 vPaper; in float vFold;
uniform vec3 uSheetInk;             // the colour of a sheet that is still flat (the page it came from)
out vec4 o;
void main(){
  vec3 n = normalize(cross(dFdx(vW), dFdy(vW))), v = normalize(uEye - vW);
  if (dot(n, v) < 0.) n = -n;
  vec3 paper = gl_FrontFacing ? vPaper.rgb : mix(vec3(1., .985, .95), vPaper.rgb, .78);  // origami paper: the back is paler
  vec3 l = normalize(uSunDir + vec3(0., .22, .1));
  float d = dot(n, l), front = max(d, 0.), through = max(-d, 0.);
  vec3 sky = mix(uHaze, uAmbient, .5 + .5 * n.y) * .9;
  sky = mix(sky, vec3(dot(sky, vec3(.3, .55, .15))), .55) * (1. + .55 * uMoon) + .06;   // by moonlight colours stay colours
  vec3 c = paper * (sky * .82 + uLight * front * .5) + paper * paper * uLight * through * (.3 + .55 * uGlow);
  c = c / (1. + max(c - .8, 0.));
  float dist = length(vW - uEye);
  float e = min(min(vEdge.x, vEdge.y), vEdge.z), wide = fwidth(e);
  c += (smoothstep(wide * 1.6, 0., e) * .11 - smoothstep(.09, 0., e) * .035) * smoothstep(60., 6., dist);  // creases catch the light
  c += tooth(vSheet * .8) * .06 * smoothstep(26., 4., dist);
  float haze = 1. - exp(-max(dist - 7., 0.) * .0125);
  c = mix(c, mix(uHaze, uHorizon, .35), clamp(haze + (1. - vPaper.a) * .82, 0., .94));
  float flat1 = 1. - smoothstep(.0, .16, vFold);
  c = mix(c, uSheetInk + tooth(vSheet) * .02, flat1);
  o = vec4(grain(c, gl_FragCoord.xy), 1.);
}
