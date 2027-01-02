#!/usr/bin/env python3
"""
Builds app/src/main/assets/emoji_data.txt and app/src/main/assets/emoji_skin_tones.txt from open Unicode data
(no app's or keyboard's data is used). English names only.
  - emojibase-data (MIT)               : emoji list, groups, order, skin tone variants
  - cldr-annotations-full / -derived   : the English names (Unicode License v3, Unicode CLDR)
Run:  npm install emojibase-data cldr-annotations-full cldr-annotations-derived-full
      python3 tools/build_emoji_data.py <path to node_modules> <assets folder>
emoji_data.txt line format:   <emoji> - <English name> | <English keywords, comma separated>   ("## Category" lines start a category, "# ..." lines are comments)
"""
import json, sys, re, os

nm, outdir = sys.argv[1], sys.argv[2]

def strip(e): return e.replace('\ufe0f', '').replace('\ufe0e', '')
def clean(s): return re.sub(r'[\t\r\n|]', ' ', s).strip()

SMALL = {'with', 'of', 'and', 'in', 'on', 'the', 'a', 'an', 'for', 'to', 'at', 'by', 'or', 'from', 'as'}
def cap_part(p):
    for i, ch in enumerate(p):
        if ch.isalpha():
            return p[:i] + ch.upper() + p[i + 1:]
    return p
def title(name):
    out, first = [], True
    for tok in name.split(' '):
        if any(c.isupper() for c in tok):
            out.append(tok); first = False; continue
        core = re.sub(r'^\W+|\W+$', '', tok).lower()
        after_colon = bool(out) and out[-1].endswith(':')
        if core in SMALL and not first and not after_colon:
            out.append(tok)
        else:
            out.append('-'.join(cap_part(x) for x in tok.split('-')))
        first = False
    return ' '.join(out)

data = json.load(open(f'{nm}/emojibase-data/en/data.json'))
a = json.load(open(f'{nm}/cldr-annotations-full/annotations/en/annotations.json'))['annotations']['annotations']
b = json.load(open(f'{nm}/cldr-annotations-derived-full/annotationsDerived/en/annotations.json'))['annotationsDerived']['annotations']
ann = {strip(k): v for k, v in a.items()}
der = {strip(k): v for k, v in b.items()}

def en_name(e):
    k = strip(e['emoji'])
    v = ann.get(k) or der.get(k)
    name = v['tts'][0] if v and v.get('tts') else ''
    return title(clean(name or e['label']))

def en_keywords(e, name):
    k = strip(e['emoji'])
    v = ann.get(k) or der.get(k)
    tags = list(v.get('default', [])) if v else []
    tags += e.get('tags', [])
    have = set(re.findall(r'\w+', name.lower()))
    out = []
    for t in tags:
        t = clean(t).lower()
        if t and t not in out and t not in have:
            out.append(t)
    return out

tone_mods = ['\U0001F3FB', '\U0001F3FC', '\U0001F3FD', '\U0001F3FE', '\U0001F3FF']
tone_names = []
for m in tone_mods:
    v = der.get('\U0001F44B' + m)
    t = v['tts'][0] if v and v.get('tts') else ''
    tone_names.append(title(t.split(': ', 1)[1] if ': ' in t else t))

GROUPS = ['Smileys and emotion', 'People and body', 'Animals and nature', 'Food and drink', 'Travel and places',
          'Activities', 'Objects', 'Symbols', 'Flags']
group_ids = [0, 1, 3, 4, 5, 6, 7, 8, 9]          # emojibase groups (2 = components, left out)

rows = []
for e in data:
    g = e.get('group')
    if g is None or g not in group_ids or 'order' not in e:
        continue
    skins = []
    if e.get('skins'):
        by = {}
        for s in e['skins']:
            tn = s.get('tone')
            tl = tn if isinstance(tn, list) else [tn]
            if len(set(tl)) == 1 and tl[0] in (1, 2, 3, 4, 5):
                by.setdefault(tl[0], s['emoji'])
        if len(by) == 5:
            skins = [by[i] for i in (1, 2, 3, 4, 5)]
    nm_ = en_name(e)
    rows.append((e['order'], group_ids.index(g), e['emoji'], nm_, skins, en_keywords(e, nm_)))
rows.sort()

with open(os.path.join(outdir, 'emoji_data.txt'), 'w', encoding='utf-8') as f:
    f.write("# emoji_data.txt - the emoji list of the Dictate emoji panel (own file of this app, English names only).\n")
    f.write("# Line format:   <emoji> - <English name> | <English keywords, separated by commas>   (the keywords are optional)\n")
    f.write("# A line that starts with ## begins a category (the tabs of the panel, in this order). Other lines that start with # are comments.\n")
    f.write("# The emoji panel, the emoji search and the screen reader all read their data from this file. The search finds the English name words and the English keywords. The screen reader speaks only the name.\n")
    f.write("# The five skin tone variants of some emoji are in emoji_skin_tones.txt.\n\n")
    cur = -1
    for _, g, emoji, name, _s, kw in rows:
        if g != cur:
            f.write('\n## ' + GROUPS[g] + '\n'); cur = g
        f.write(f'{emoji} - {name}' + (' | ' + ', '.join(kw) if kw else '') + '\n')
with open(os.path.join(outdir, 'emoji_skin_tones.txt'), 'w', encoding='utf-8') as f:
    f.write("# emoji_skin_tones.txt - the five skin tone variants (light, medium-light, medium, medium-dark, dark) of the emoji that have them.\n")
    f.write("# Line format:   <base emoji> <light> <medium-light> <medium> <medium-dark> <dark>   (separated by spaces)\n")
    f.write('# The spoken name of a variant is the name of the base emoji in emoji_data.txt + ": " + the tone name below.\n')
    f.write('#tones ' + '|'.join(tone_names) + '\n')
    for _, g, emoji, name, skins, kw in rows:
        if skins:
            f.write(emoji + ' ' + ' '.join(skins) + '\n')
print('written', len(rows), 'emoji;', tone_names)
