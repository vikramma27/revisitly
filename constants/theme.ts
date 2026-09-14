// Revisitly design tokens — see docs/DESIGN.md for the full contract.
// Quiet editorial surfaces, one restrained accent, weight-driven hierarchy.

export const colors = {
  ink: '#1B1A17', // primary text — never pure black
  muted: '#6E6A61', // secondary text, metadata
  faint: '#98948A', // placeholders, disabled
  canvas: '#F4F1EA', // app background
  paper: '#FBF9F4', // raised surfaces
  soft: '#ECE8DD', // inset fills, wells
  line: '#E2DDD1', // 1px structural borders
  accent: '#31594A', // single accent: CTAs, active states, links
  accentSoft: '#E0EAE2', // accent tint for selected states
  accentInk: '#24453A', // pressed accent
  amber: '#A96B22', // attention (pending, warnings)
  amberSoft: '#F3E9D8',
  danger: '#A03E31',
  dangerSoft: '#F5E4E0',
} as const;

// Weight-driven type scale — hierarchy through weight and color, not just size.
export const type = {
  eyebrow: { fontSize: 11, fontWeight: '700', letterSpacing: 1.8, color: colors.faint },
  display: { fontSize: 32, fontWeight: '800', letterSpacing: -0.8, color: colors.ink },
  title: { fontSize: 22, fontWeight: '800', letterSpacing: -0.4, color: colors.ink },
  heading: { fontSize: 17, fontWeight: '700', color: colors.ink },
  body: { fontSize: 15, fontWeight: '400', lineHeight: 23, color: colors.ink },
  caption: { fontSize: 13, fontWeight: '400', color: colors.muted, lineHeight: 19 },
  mono: { fontSize: 11, fontWeight: '600', letterSpacing: 0.6 },
} as const;

export const radii = { xs: 8, sm: 12, md: 16, lg: 20, xl: 28, pill: 999 } as const;

export const space = (n: number) => n * 4;

