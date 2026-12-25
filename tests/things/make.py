"""Makes one small file of every kind for the tests, with the usual tools (openpyxl, python-docx, python-pptx, odfpy, ebooklib, reportlab, Pillow, ffmpeg).
   python tests/things/make.py      The results are kept in the repository, so this is needed only when they should change."""
import datetime, io, math, os, subprocess, sys
here = os.path.dirname(os.path.abspath(__file__)); at = lambda n: os.path.join(here, n)
from PIL import Image, ImageDraw, ImageFont

# a picture: evening hills, and one with words in it
im = Image.new('RGB', (900, 1200)); d = ImageDraw.Draw(im)
for y in range(1200): k = y / 1200; d.line([(0, y), (900, y)], fill=(int(250 - 120 * k), int(170 - 70 * k), int(120 + 60 * k)))
d.ellipse([560, 240, 760, 440], fill=(255, 236, 196))
for n, (c, b) in enumerate([((196, 110, 118), 620), ((142, 78, 104), 780), ((82, 52, 84), 930), ((38, 30, 56), 1060)]): d.polygon([(0, 1200)] + [(x, b - 70 * abs(math.sin(x / (170 + 40 * n) + n)) - 30 * math.sin(x / 61 + n)) for x in range(0, 901, 30)] + [(900, 1200)], fill=c)
im.save(at('hills.jpg'), quality=80)
font = lambda s: ImageFont.truetype('C:/Windows/Fonts/arial.ttf' if os.name == 'nt' else 'DejaVuSans.ttf', s)
im = Image.new('RGB', (720, 1280), '#ffffff'); d = ImageDraw.Draw(im); d.rectangle([0, 0, 720, 110], fill='#1f55c4'); d.text((40, 32), 'Bread, step by step', font=font(40), fill='white')
for k, s in enumerate(['Mix 500 g flour with 350 g water.', 'Rest for forty minutes.', 'Add 10 g salt and the starter.', 'Fold four times, once every half hour.', 'Shape, then cool overnight.', 'Bake at 240 degrees in a closed pot.']): d.text((40, 190 + 120 * k), s, font=font(34), fill='#10211f')
im.save(at('screenshot.png'))

import openpyxl
from openpyxl.styles import Alignment, Font, PatternFill
w = openpyxl.Workbook(); s = w.active; s.title = 'Loads'
s.append(['Support', 'Weight', 'Date', 'Used', 'Cost', 'Note'])
for k in range(40): s.append([f'PS-{k + 1:03d}', 1200.5 + k * 37.25, datetime.date(2026, 3, 1) + datetime.timedelta(days=k), .42 + k / 100, 1450 * (k + 1), 'Spring, checked twice' if k % 7 == 3 else None])
s['B42'] = '=SUM(B2:B41)'; s['A42'] = 'Total'
for c in s[1]: c.font = Font(bold=True, color='FFFFFFFF'); c.fill = PatternFill('solid', fgColor='FF1F55C4')
for r in range(2, 42): s.cell(r, 2).number_format = '#,##0.00'; s.cell(r, 3).number_format = 'd mmm yyyy'; s.cell(r, 4).number_format = '0%'; s.cell(r, 5).number_format = '"₹" #,##0'
s['F5'].fill = PatternFill('solid', fgColor='FFFFE08A'); s.column_dimensions['F'].width = 34; s.column_dimensions['A'].width = 14; s.freeze_panes = 'B2'
t = w.create_sheet('Plan'); t.merge_cells('A1:C1'); t['A1'] = 'Three weeks & <no> more'; t['A1'].font = Font(bold=True); t['A1'].alignment = Alignment(horizontal='center')
for k, (a, b, c) in enumerate([('Week', 'What', 'Done'), (1, 'Read the code', True), (2, 'Model the loop', False), (3, 'Check with the table', False)]): t.append([a, b, c])
t['E5'] = datetime.datetime(2026, 5, 4, 15, 30); t['E5'].number_format = 'dd/mm/yyyy hh:mm'; t['E6'] = -1234.5; t['E6'].number_format = '#,##0.0;(#,##0.0)'; t['E7'] = 0.000123; t['E8'] = 1 / 3; t['E9'] = 27; t['E9'].number_format = '0.0" mm"'
w.save(at('loads.xlsx'))
import xlsxwriter
w = xlsxwriter.Workbook(at('stream.xlsx'), {'constant_memory': True}); s = w.add_worksheet('Inline'); s.write_row(0, 0, ['Name', 'Value']); [s.write_row(k, 0, [f'Row {k}', k / 8]) for k in range(1, 12)]; w.close()
open(at('trips.csv'), 'w', encoding='utf-8', newline='').write('City;Days;Price\r\nLisbon;4;"1,250.00"\r\n"Porto; old town";2;430\r\n"He said ""go""";1;-12\r\n')

from docx import Document
from docx.shared import Inches
d = Document(); d.core_properties.title = 'Why pipes need room'; d.core_properties.author = 'Course notes'; d.add_heading('Why pipes need room', 0); d.add_paragraph('A long pipe grows when it gets hot. If nothing gives way, the force goes into the supports.')
d.add_heading('What helps', 1); p = d.add_paragraph('Three things help, and '); p.add_run('a loop').bold = True; p.add_run(' is the '); p.add_run('simplest').italic = True; p.add_run(' of them:')
for x in ['An expansion loop', 'An offset in the route', 'A bellows, when there is no room']: d.add_paragraph(x, style='List Bullet')
for x in ['Find the hot length', 'Read the movement from the table', 'Size the loop']: d.add_paragraph(x, style='List Number')
t = d.add_table(rows=1, cols=3); [setattr(c, 'text', x) for c, x in zip(t.rows[0].cells, ['Steel', '100 °C', '200 °C'])]
for row in [('Carbon', '1.1 mm', '2.3 mm'), ('Stainless', '1.6 mm', '3.3 mm')]: [setattr(c, 'text', x) for c, x in zip(t.add_row().cells, row)]
im = Image.open(at('hills.jpg')).resize((300, 400)); b = io.BytesIO(); im.save(b, 'JPEG', quality=70); b.seek(0); d.add_picture(b, width=Inches(2)); d.add_heading('Remember', 2); d.add_paragraph('The movement depends on the length, not on the width.'); d.save(at('pipes.docx'))

from pptx import Presentation
from pptx.util import Inches as In, Pt
from pptx.dml.color import RGBColor
p = Presentation(); p.core_properties.title = 'Loops in ten minutes'; s = p.slides.add_slide(p.slide_layouts[0]); s.shapes.title.text = 'Loops in ten minutes'; s.placeholders[1].text = 'What to remember from the course'
s = p.slides.add_slide(p.slide_layouts[1]); s.shapes.title.text = 'Three rules'; f = s.placeholders[1].text_frame; f.text = 'Heat makes it longer'; q = f.add_paragraph(); q.text = 'Length counts, width does not'; q.level = 1; f.add_paragraph().text = 'Give it room'
s = p.slides.add_slide(p.slide_layouts[6]); s.background.fill.solid(); s.background.fill.fore_color.rgb = RGBColor(0x14, 0x33, 0x3a); b.seek(0); s.shapes.add_picture(b, In(5.5), In(1), In(3.6), In(4.8)); t = s.shapes.add_textbox(In(.6), In(2.4), In(4.4), In(2)); r = t.text_frame.paragraphs[0].add_run(); r.text = 'An evening walk helps too.'; r.font.size = Pt(32); r.font.bold = True; r.font.color.rgb = RGBColor(0xff, 0xff, 0xff)
s = p.slides.add_slide(p.slide_layouts[5]); s.shapes.title.text = 'The table'; g = s.shapes.add_table(3, 3, In(1), In(2), In(8), In(2)).table
for r, row in enumerate([('Steel', '100', '200'), ('Carbon', '1.1', '2.3'), ('Stainless', '1.6', '3.3')]): [setattr(g.cell(r, c), 'text', x) for c, x in enumerate(row)]
p.save(at('loops.pptx'))

from odf import table as T, text as X, draw as D, style as Y
from odf.opendocument import OpenDocumentPresentation, OpenDocumentSpreadsheet, OpenDocumentText
o = OpenDocumentSpreadsheet(); t = T.Table(name='Seeds')
for row in [('Plant', 'Weeks'), ('Basil', 6), ('Thyme', 12)]:
    r = T.TableRow(); t.addElement(r)
    for v in row: c = T.TableCell(valuetype='float', value=v) if isinstance(v, int) else T.TableCell(valuetype='string'); c.addElement(X.P(text=str(v))); r.addElement(c)
o.spreadsheet.addElement(t); o.save(at('seeds.ods'))
o = OpenDocumentText(); fat = Y.Style(name='Fat', family='text'); fat.addElement(Y.TextProperties(fontweight='bold')); o.automaticstyles.addElement(fat); o.text.addElement(X.H(outlinelevel=1, text='A letter to the garden')); q = X.P(text='Water early, '); q.addElement(X.Span(stylename=fat, text='never')); q.addText(' at noon.'); o.text.addElement(q); l = X.List(); [(i := X.ListItem(), i.addElement(X.P(text=x)), l.addElement(i)) for x in ['Basil', 'Thyme']]; o.text.addElement(l); o.save(at('garden.odt'))
o = OpenDocumentPresentation(); pl = Y.PageLayout(name='L'); pl.addElement(Y.PageLayoutProperties(pagewidth='28cm', pageheight='21cm')); o.automaticstyles.addElement(pl); m = Y.MasterPage(name='M', pagelayoutname=pl); o.masterstyles.addElement(m); pg = D.Page(masterpagename=m); o.presentation.addElement(pg); f = D.Frame(width='24cm', height='4cm', x='2cm', y='2cm'); f.setAttribute('class', 'title'); b2 = D.TextBox(); b2.addElement(X.P(text='The garden year')); f.addElement(b2); pg.addElement(f); f = D.Frame(width='24cm', height='10cm', x='2cm', y='8cm'); b2 = D.TextBox(); b2.addElement(X.P(text='Sow in March, plant in May.')); f.addElement(b2); pg.addElement(f); o.save(at('garden.odp'))

from ebooklib import epub
b3 = epub.EpubBook(); b3.set_identifier('x'); b3.set_title('A small book of birds'); b3.set_language('en'); b3.add_author('Nobody in particular'); cs = []
for k, (h, body) in enumerate([('The heron', '<p>It stands still for an <em>hour</em> and moves for a second.</p><blockquote>Patience is a way of moving.</blockquote>'), ('The swift', '<p>It sleeps in the air.</p><ul><li>eats there</li><li>drinks there</li></ul><p>It lands only to nest.</p>')]): c = epub.EpubHtml(title=h, file_name=f'c{k}.xhtml'); c.content = f'<html><body><h1>{h}</h1>{body}</body></html>'; b3.add_item(c); cs.append(c)
b3.toc = cs; b3.add_item(epub.EpubNcx()); b3.add_item(epub.EpubNav()); b3.spine = cs; epub.write_epub(at('birds.epub'), b3)
open(at('notes.md'), 'w', encoding='utf-8', newline='\n').write('# Coffee, slowly\n\nWater at **93 degrees**, not more. The [grind](https://example.org) is *everything*.\n\n- 15 g coffee\n  - freshly ground\n- 250 g water\n\n1. Bloom\n2. Pour\n\n> Wait for it.\n\n| Time | Water |\n|---|---|\n| 0:30 | 50 g |\n\n```\npour(250)\n```\n')

from reportlab.lib.pagesizes import A4
from reportlab.pdfgen import canvas
c = canvas.Canvas(at('manual.pdf'), pagesize=A4); c.setTitle('The little loop manual')
for page, (h, ls) in enumerate([('The little loop manual', ['A hot pipe grows. A loop lets it.', 'This manual fits on three pages.']), ('How long is long?', ['Take the hot length between two anchors.', 'Ten metres of steel grow twelve millimetres for each hundred degrees.']), ('And then?', ['Draw the loop in the middle, not at the end.', 'Guide it on both sides.'])]):
    c.setFillColorRGB(.08, .2, .23); c.rect(0, 700, 600, 142, fill=1, stroke=0); c.setFillColorRGB(1, 1, 1); c.setFont('Helvetica-Bold', 30); c.drawString(56, 752, h); c.setFillColorRGB(.06, .13, .12); c.setFont('Times-Roman', 17)
    for k, l in enumerate(ls): c.drawString(56, 640 - 30 * k, l)
    c.setStrokeColorRGB(.93, .33, .2); c.setLineWidth(5); y = 380 - 60 * page; c.lines([(56, y, 220, y), (220, y, 220, y + 130), (220, y + 130, 370, y + 130), (370, y + 130, 370, y), (370, y, 540, y)]); c.showPage()
c.save()
ff = lambda *a: subprocess.run(['ffmpeg', '-v', 'error', '-y', *a], check=True)
ff('-f', 'lavfi', '-i', 'aevalsrc=0.35*sin(2*PI*(220+110*floor(mod(t*2\\,4)))*t)*exp(-3*mod(t\\,0.5)):s=22050:d=6', '-c:a', 'aac', '-b:a', '48k', at('tune.m4a'))
ff('-loop', '1', '-i', at('hills.jpg'), '-i', at('tune.m4a'), '-t', '6', '-vf', "scale=720:-2,crop=720:406:0:'60+t*70'", '-r', '24', '-pix_fmt', 'yuv420p', '-c:v', 'libx264', '-preset', 'veryslow', '-crf', '30', '-c:a', 'copy', '-movflags', '+faststart', at('evening.mp4'))
