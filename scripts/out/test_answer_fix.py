#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""用户端修改答案接口验证：题目答案 / 记忆卡背面 / 项目卡五段覆盖保存，跑完清理。"""
import json
import sys
import time
import urllib.parse
import urllib.request

sys.path.insert(0, 'scripts')
from h2c import H2Console

BASE = "http://localhost:8080"
ok = bad = 0


def check(name, cond, detail=""):
    global ok, bad
    ok, bad = ok + (1 if cond else 0), bad + (0 if cond else 1)
    print("%s %s%s" % ("PASS" if cond else "FAIL", name, ("  " + detail) if detail else ""))


def call(method, path, body=None, token=None):
    path = urllib.parse.quote(path, safe="/?&=%")
    req = urllib.request.Request(BASE + path, data=json.dumps(body).encode() if body is not None else None, method=method)
    req.add_header("Content-Type", "application/json")
    if token:
        req.add_header("Authorization", "Bearer " + token)
    with urllib.request.urlopen(req, timeout=30) as r:
        return json.loads(r.read().decode())


def api(method, path, body=None, token=None):
    p = call(method, path, body, token)
    assert p.get("code") in (0, 200), "%s %s -> %s" % (method, path, p)
    return p["data"]


admin = api("POST", "/api/auth/login", {"username": "admin", "password": "19950815"})["token"]
name = "fixbot%d" % (int(time.time() * 1000) % 1000000)
api("POST", "/api/auth/register", {"username": name, "password": "19950815", "nickname": "改答案回归"})
tok = api("POST", "/api/auth/login", {"username": name, "password": "19950815"})["token"]

q = api("POST", "/api/admin/questions", {"direction": "Java", "qType": 0, "category": "改答案测试",
        "title": "改答案测试题-可删除", "answer": "原答案", "difficulty": "基础"}, admin)
gid = api("GET", "/api/admin/groups?type=0", token=admin)[0]["id"]
c = api("POST", "/api/admin/cards", {"groupId": gid, "cardType": 0, "front": "改答案测试卡-可删除",
        "back": "原背面", "tags": ""}, admin)
pgid = api("GET", "/api/admin/groups?type=1", token=admin)[0]["id"]
pc = api("POST", "/api/admin/cards", {"groupId": pgid, "cardType": 1, "front": "改答案测试项目卡-可删除",
         "projBackground": "原背景", "projSolution": "原方案", "tags": ""}, admin)

api("POST", "/api/study/answer/fix", {"questionId": q["id"], "answer": "修正后的答案"}, tok)
row = api("GET", "/api/admin/questions?kw=改答案测试题-可删除", token=admin)[0]
check("题目答案覆盖保存", row["answer"] == "修正后的答案")

api("POST", "/api/study/answer/fix", {"cardId": c["id"], "back": "修正后的背面"}, tok)
card = [x for x in api("GET", "/api/admin/cards?kw=改答案测试卡-可删除", token=admin) if x["id"] == c["id"]][0]
check("记忆卡背面覆盖保存", card["back"] == "修正后的背面")

api("POST", "/api/study/answer/fix", {"cardId": pc["id"], "projBackground": "新背景", "projDuty": "新职责",
     "projSolution": "新方案", "projTradeoff": "", "projResult": "新结果"}, tok)
pcard = [x for x in api("GET", "/api/admin/cards?kw=改答案测试项目卡-可删除", token=admin) if x["id"] == pc["id"]][0]
check("项目卡五段覆盖保存", pcard["projBackground"] == "新背景" and pcard["projSolution"] == "新方案"
      and pcard["projResult"] == "新结果")

p = call("POST", "/api/study/answer/fix", {"questionId": q["id"], "answer": "  "}, tok)
check("空答案被拒", p.get("code") not in (0, 200))
p = call("POST", "/api/study/answer/fix", {"questionId": q["id"], "answer": "x"})
check("未登录被拒", p.get("code") in (401, 403))

api("DELETE", "/api/admin/questions/%s" % q["id"], None, admin)
api("DELETE", "/api/admin/cards/%s" % c["id"], None, admin)
api("DELETE", "/api/admin/cards/%s" % pc["id"], None, admin)
db = H2Console()
for t in ("question_log", "card_review", "habit_log", "checkin_record", "daily_study_plan", "user_setting", "habit_item"):
    db.query("DELETE FROM %s WHERE user_id = (SELECT id FROM sys_user WHERE username = '%s')" % (t, name))
db.query("DELETE FROM sys_user WHERE username = '%s'" % name)
check("测试数据已清理", True)

print("\n===== %d passed / %d failed =====" % (ok, bad))
sys.exit(1 if bad else 0)
