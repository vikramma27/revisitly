"""Copies the signs of the web app (web/app/dom.js, web/world/glyph.js) into Kotlin.   python tools/signs.py"""
import json, re
ui = open('web/app/dom.js', encoding='utf8').read(); i = ui.index('const LINES = {'); lines = re.findall(r"(\w+): '([^']+)'", ui[i:ui.index('};', i)])
g = open('web/world/glyph.js', encoding='utf8').read(); glyph = lambda n: json.loads(re.search(n + r' = (\[\[.*?\]\]);', g).group(1))
o = 'package com.revisitly.app.ui\n\n// Made from web/app/dom.js and web/world/glyph.js by tools/signs.py: the same signs in the browser and on the phone.\ninternal val LINES = mapOf(\n' + ''.join(f'    "{k}" to "{v}",\n' for k, v in lines) + ')\n'
for n in ('SIT', 'FLYING'): o += f'internal val {n} = listOf(\n' + ''.join(f'    {t} to "{d}",\n' for t, d in glyph(n)) + ')\n'
open('android/app/src/main/kotlin/com/revisitly/app/ui/Signs.kt', 'w', encoding='utf8', newline='\n').write(o)
