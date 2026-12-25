"""Makes the font files of Revisitly from the original ones (all under the SIL Open Font License, texts in web/fonts).
   python -I tools/fonts.py FOLDER_WITH_ORIGINALS
   Avara            https://gitlab.com/velvetyne/Avara (fonts/webfonts)
   Piazzolla        https://github.com/google/fonts/tree/main/ofl/piazzolla
   Alegreya Sans    https://github.com/google/fonts/tree/main/ofl/alegreyasans
Only what our pages can show is kept, and sizes and word gaps are matched, so that the three sit well side by side on the web and on Android."""
import os, site, sys
sys.path.append(site.getusersitepackages())
from fontTools import subset
from fontTools.ttLib import TTFont
from fontTools.varLib import instancer

FROM, ROOT = sys.argv[1], os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
LATIN = '20-7E,A0-24F,259,2BB-2DD,300-304,306-30C,323,326-328,331,1E00-1EFF,2010-2027,2030-203A,2044,2070-208E,20A0-20BF,2116,2122,2190-2199,2212,2215,2248,2260,2264-2265,FB01-FB02'
MORE = LATIN + ',370-3FF,400-45F,490-491,4B0-4B1'
# name, original, signs, axes, size, word gap (in em, added)
FONTS = [('cut', 'Avara-Bold.ttf', LATIN, None, 1, -.09), ('cut_black', 'Avara-Black.ttf', LATIN, None, 1, -.09),
         ('own', 'Piazzolla_opsz-wght.ttf', MORE, {'wght': (400, 800)}, 1, .055),
         ('plain', 'AlegreyaSans-Regular.ttf', MORE, None, 1.09, 0), ('plain_medium', 'AlegreyaSans-Medium.ttf', MORE, None, 1.09, 0), ('plain_bold', 'AlegreyaSans-Bold.ttf', MORE, None, 1.09, 0)]
for name, src, signs, axes, size, gap in FONTS:
    f = TTFont(os.path.join(FROM, src))
    if axes: f = instancer.instantiateVariableFont(f, axes)
    o = subset.Options(); o.layout_features = ['kern', 'liga', 'calt', 'ccmp', 'locl', 'mark', 'mkmk', 'rlig', 'lnum', 'tnum']; o.name_IDs = [0, 1, 2, 3, 4, 5, 6, 13, 14]; o.notdef_outline = True; o.hinting = False
    s = subset.Subsetter(o); s.populate(unicodes=subset.parse_unicodes(signs)); s.subset(f)
    em, cmap = f['head'].unitsPerEm, f.getBestCmap()
    for g in {cmap[c] for c in (0x20, 0xA0) if c in cmap}: w, left = f['hmtx'][g]; f['hmtx'][g] = (max(0, round(w + gap * em)), left)
    if size != 1: f['head'].unitsPerEm = round(em / size)
    apk = os.path.join(ROOT, 'android/app/src/main/res/font', name + '.ttf'); web = os.path.join(ROOT, 'web/fonts', name.replace('_', '-') + '.woff2')
    f.flavor = None; f.save(apk); f.flavor = 'woff2'; f.save(web); print(name, 'android', os.path.getsize(apk), 'web', os.path.getsize(web), 'signs', len(cmap))
