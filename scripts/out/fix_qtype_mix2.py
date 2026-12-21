#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""第二轮：迁完剩余混入题（首轮 dump 被 H2 控制台 1000 行截断，名单不全）。

剩余 q_type=1 非项目类题目已核实全部带 ✅ 前缀（面试题同源批次），
整批按分类条件改回 q_type=0；#1488（DDD 知识点）分类从虚拟电厂归位架构设计。
"""
import html
import json
import sys

sys.path.insert(0, 'scripts')
from h2c import H2Console

db = H2Console()
cells = db.query("SELECT id, category, title FROM interview_question "
                 "WHERE q_type=1 AND category NOT IN ('虚拟电厂','能源云','设备侧协议') ORDER BY id LIMIT 900")
move = [{'id': int(cells[i]), 'category': html.unescape(cells[i + 1]), 'title': html.unescape(cells[i + 2])}
        for i in range(0, len(cells), 3)]
assert all(r['title'].startswith('✅') for r in move), '存在不带✅的待复核题，中止'
print('第二轮迁移：%d 道' % len(move))
with open('scripts/out/qtype_move_backup2.json', 'w', encoding='utf-8') as f:
    json.dump(move, f, ensure_ascii=False, indent=1)

db.query("UPDATE interview_question SET q_type=0 WHERE q_type=1 AND category NOT IN ('虚拟电厂','能源云','设备侧协议')")
db.query("UPDATE interview_question SET category='架构设计' WHERE id=1488 AND category='虚拟电厂'")
db.query("UPDATE daily_study_plan SET project_question_ids=NULL, project_question_review_ids=NULL, "
         "project_question_total=0, project_question_done=0 WHERE biz_date=CURRENT_DATE")

iv = db.scalar('SELECT COUNT(*) FROM interview_question WHERE q_type=0 AND status=1')
sc = db.scalar('SELECT COUNT(*) FROM interview_question WHERE q_type=1 AND status=1')
cats = db.query('SELECT category, COUNT(*) FROM interview_question WHERE q_type=1 GROUP BY category ORDER BY category')
print('最终：面试题 %s 道 / 场景题 %s 道' % (iv, sc))
print('场景题分类:', [html.unescape(c) for c in cats])
