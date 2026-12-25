// Packs files into a zip archive, so that a library can be taken along as something every computer opens. Nothing is squeezed: pictures and films are small already.
const TABLE = Uint32Array.from({ length: 256 }, (_, n) => { for (let k = 0; k < 8; k++) n = n & 1 ? 0xEDB88320 ^ (n >>> 1) : n >>> 1; return n >>> 0; });
export function crc(b) { let c = 0xFFFFFFFF; for (let i = 0; i < b.length; i++) c = TABLE[(c ^ b[i]) & 255] ^ (c >>> 8); return (c ^ 0xFFFFFFFF) >>> 0; }
/** list: [{ name, bytes }]. Gives the pieces of the archive, ready for a Blob. */
export function pack(list, at = new Date()) {
  const out = [], dir = [], enc = new TextEncoder(), time = at.getHours() << 11 | at.getMinutes() << 5 | at.getSeconds() >> 1, day = Math.max(0, at.getFullYear() - 1980) << 9 | at.getMonth() + 1 << 5 | at.getDate(); let pos = 0;
  const head = (n, f) => { const b = new Uint8Array(n), v = new DataView(b.buffer); let p = 0; f((x, s) => { s === 4 ? v.setUint32(p, x, true) : v.setUint16(p, x, true); p += s; }); return b; };
  for (const { name, bytes } of list) { const n = enc.encode(name), c = crc(bytes), same = w => { w(20, 2); w(0x800, 2); w(0, 2); w(time, 2); w(day, 2); w(c, 4); w(bytes.length, 4); w(bytes.length, 4); w(n.length, 2); w(0, 2); }; out.push(head(30, w => { w(0x04034b50, 4); same(w); }), n, bytes); dir.push(head(46, w => { w(0x02014b50, 4); w(20, 2); same(w); w(0, 2); w(0, 2); w(0, 2); w(0, 4); w(pos, 4); }), n); pos += 30 + n.length + bytes.length; }
  const size = dir.reduce((a, b) => a + b.length, 0); return [...out, ...dir, head(22, w => { w(0x06054b50, 4); w(0, 2); w(0, 2); w(list.length, 2); w(list.length, 2); w(size, 4); w(pos, 4); w(0, 2); })];
}
