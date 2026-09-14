# Design System: Revisitly

Quiet editorial tool. Calm like a well-bound notebook, precise like a good index.

## 1. Atmosphere
Density 5, variance 3, motion 2. Gallery-airy but functional — generous whitespace, information that scales from phone to laptop, hierarchy through weight and restraint. Nothing decorative that doesn't help a decision.

## 2. Color
- **Canvas** (#F4F1EA) — app background, warm paper
- **Paper** (#FBF9F4) — raised surfaces
- **Ink** (#1B1A17) — primary text (never pure black)
- **Muted** (#6E6A61) — secondary text · **Faint** (#98948A) — placeholders
- **Line** (#E2DDD1) — 1px structural borders · **Soft** (#ECE8DD) — inset wells
- **Pine accent** (#31594A) — THE single accent: CTAs, links, active states. Tint (#E0EAE2) for selection.
- **Amber** (#A96B22) — attention only (pending changes) · **Rust** (#A03E31) — destructive only.

Banned: purple/blue gradients, neon glows, rainbow accents, pure black, glassmorphism.

## 3. Typography
System grotesque stack, weight-driven hierarchy. Scale: display 32/800/-0.8 · title 22/800 · heading 17/700 · body 15/400 (23 leading) · caption 13/muted · eyebrow 11/700/1.8 tracking (used sparingly for section markers). Eyebrows carry meaning (screen purpose), never decoration.

## 4. Components
- **Surface:** paper fill, 1px line border, radius 20, padding 18. Not everything gets a card — lists inside a topic use dividers instead.
- **PrimaryButton:** ink fill (accent for the one true primary action per screen), radius 16, minHeight 50, pressed state darkens with 1px translate. Disabled: 45% opacity.
- **Inputs:** soft well fill (#ECE8DD), radius 12, no borders until focus-relevant. Label above, never floating.
- **Chips:** pill radius, soft fill; selected = accentSoft + accent text.
- **Empty states:** composed — a statement of what will live here + the next action. Never feature ads.
- **Dividers** over cards for repeated list items (resource rows).

## 5. Layout
Phone-first single column, max-width 680 (reading forms) / 880 (lists) centered on web. Screen header pattern: eyebrow → display title → one-line caption. Tab bar is the stable navigation on phone; web keeps the same column, no stretched phone UI.

## 6. Motion
Communicates state only: pressed darken/translate, syncing pulse on the status dot. No staggered reveals, no parallax, no decorative loops.

## 7. Anti-patterns
Emoji as icons · fake KPI cards · cards around single elements · hero illustrations · "AI" labels · dashboard SaaS layouts · centered hero sections · pure black text.
