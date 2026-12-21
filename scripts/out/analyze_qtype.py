#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""排查 q_type=1（项目场景题）里混入的面试题：分类分布 + 跨池重复题干 + 知识点类候选。"""
import html
import json
import sys
from collections import Counter, defaultdict

sys.path.insert(0, 'scripts')
from h2c import H2Console

db = H2Console()
cells = db.query('SELECT id, q_type, direction, category, title FROM interview_question WHERE status=1 ORDER BY id')
rows = []
for i in range(0, len(cells), 5):
    rid, qt, direction, cat, title = [html.unescape(c) for c in cells[i:i + 5]]
    rows.append({'id': int(rid), 'qType': int(qt), 'direction': direction, 'category': cat, 'title': title})

with open('scripts/out/questions_dump.json', 'w', encoding='utf-8') as f:
    json.dump(rows, f, ensure_ascii=False, indent=1)

iv = [r for r in rows if r['qType'] == 0]
sc = [r for r in rows if r['qType'] == 1]
print('面试题 %d 道 / 场景题 %d 道' % (len(iv), len(sc)))

print('\n== 面试题分类分布 ==')
for cat, n in sorted(Counter(r['category'] for r in iv).items()):
    print('%4d  %s' % (n, cat))
print('\n== 场景题分类分布 ==')
for cat, n in sorted(Counter(r['category'] for r in sc).items()):
    print('%4d  %s' % (n, cat))

iv_titles = defaultdict(list)
for r in iv:
    iv_titles[r['title'].strip().lstrip('✅').strip()].append(r)
dup = []
for r in sc:
    key = r['title'].strip().lstrip('✅').strip()
    if key in iv_titles:
        dup.append((r, iv_titles[key]))
print('\n== 跨池同题干（场景题 vs 面试题）%d 道 ==' % len(dup))
for r, matches in dup:
    print('场景#%s [%s] %s  <-> 面试#%s [%s]' % (
        r['id'], r['category'], r['title'], ','.join(str(m['id']) for m in matches), matches[0]['category']))

iv_cats = {r['category'] for r in iv}
suspect = [r for r in sc if r['category'] in iv_cats]
print('\n== 场景题落在面试题分类里的 %d 道（分类=%s）==' % (
    len(suspect), sorted({r['category'] for r in suspect})))
by_cat = defaultdict(list)
for r in suspect:
    by_cat[r['category']].append(r)
for cat in sorted(by_cat):
    print('\n【%s】%d 道' % (cat, len(by_cat[cat])))
    for r in by_cat[cat]:
        print('  #%s %s' % (r['id'], r['title']))
