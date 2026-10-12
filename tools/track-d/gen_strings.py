# Regenerates res/values/strings_d.xml (Arabic) and res/values-en/strings_d.xml from strings_d.tsv (key \t ar \t en).
import os
here = os.path.dirname(os.path.abspath(__file__))
root = os.path.join(here, '..', '..', 'app', 'src', 'main', 'res')
rows = [l.rstrip('\n').split('\t') for l in open(os.path.join(here, 'strings_d.tsv'), encoding='utf-8') if l.strip()]
def esc(s, ar):
    s = s.replace('&', '&amp;').replace('<', '&lt;')
    if ar: s = s.replace("'", "\\'")
    return s
for col, d, ar in ((1, 'values', True), (2, 'values-en', False)):
    out = ['<?xml version="1.0" encoding="utf-8"?>', '<!-- [track-d] TTS, AI, stats, Plus. Generated from tools/track-d/strings_d.tsv by gen_strings.py -->', '<resources>']
    out += [f'    <string name="{r[0]}">{esc(r[col], ar)}</string>' for r in rows]
    out.append('</resources>')
    open(os.path.join(root, d, 'strings_d.xml'), 'w', encoding='utf-8').write('\n'.join(out) + '\n')
print(len(rows), 'strings')
