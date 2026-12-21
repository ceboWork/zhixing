#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""把混入项目场景题池（q_type=1）的面试题改回 q_type=0。

判定：场景题中分类不属于三大项目类（虚拟电厂/能源云/设备侧协议）的行，
全部是知识点类面试题（✅ 前缀、与面试题池同源）。
先备份受影响行到 qtype_move_backup.json，再改 q_type，
最后把当日计划的项目场景题池置空，让服务端按新数据重抽。
回滚：按备份里的 id 列表 UPDATE interview_question SET q_type=1。
"""
import json
import sys

sys.path.insert(0, 'scripts')
from h2c import H2Console

PROJECT_CATS = {'虚拟电厂', '能源云', '设备侧协议'}

rows = json.load(open('scripts/out/questions_dump.json', encoding='utf-8'))
move = [r for r in rows if r['qType'] == 1 and r['category'] not in PROJECT_CATS]
keep = [r for r in rows if r['qType'] == 1 and r['category'] in PROJECT_CATS]
print('拟迁回面试题池：%d 道；保留场景题：%d 道' % (len(move), len(keep)))
assert not any(r['title'].startswith('✅') for r in keep), '项目类里仍有✅题，需人工复核'

with open('scripts/out/qtype_move_backup.json', 'w', encoding='utf-8') as f:
    json.dump(move, f, ensure_ascii=False, indent=1)
print('备份已写入 scripts/out/qtype_move_backup.json')

db = H2Console()
ids = ','.join(str(r['id']) for r in move)
db.query('UPDATE interview_question SET q_type=0 WHERE id IN (%s)' % ids)
db.query("UPDATE daily_study_plan SET project_question_ids=NULL, project_question_review_ids=NULL, "
         "project_question_total=0, project_question_done=0 WHERE biz_date=CURRENT_DATE")

left = db.scalar('SELECT COUNT(*) FROM interview_question WHERE q_type=1 AND status=1')
iv = db.scalar('SELECT COUNT(*) FROM interview_question WHERE q_type=0 AND status=1')
cats = db.query('SELECT category, COUNT(*) FROM interview_question WHERE q_type=1 AND status=1 GROUP BY category')
print('迁移后：面试题 %s 道 / 场景题 %s 道' % (iv, left))
print('场景题剩余分类:', cats)
