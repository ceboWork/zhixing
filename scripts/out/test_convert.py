#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""大类转换接口验证：题目↔卡片四向互转 + 同表换类型，跑完清理测试数据。"""
import json
import sys
import urllib.parse
import urllib.request

BASE = "http://localhost:8080"
ok = bad = 0


def check(name, cond, detail=""):
    global ok, bad
    ok, bad = ok + (1 if cond else 0), bad + (0 if cond else 1)
    print("%s %s%s" % ("PASS" if cond else "FAIL", name, ("  " + detail) if detail else ""))


def api(method, path, body=None, token=None):
    path = urllib.parse.quote(path, safe="/?&=%")
    req = urllib.request.Request(BASE + path, data=json.dumps(body).encode() if body is not None else None, method=method)
    req.add_header("Content-Type", "application/json")
    if token:
        req.add_header("Authorization", "Bearer " + token)
    with urllib.request.urlopen(req, timeout=30) as r:
        payload = json.loads(r.read().decode())
    assert payload.get("code") in (0, 200), "%s %s -> %s" % (method, path, payload)
    return payload["data"]


tok = api("POST", "/api/auth/login", {"username": "admin", "password": "19950815"})["token"]

# 前置清理：历史崩溃可能残留的测试卡/题/卡组
for c in api("GET", "/api/admin/cards?kw=转换测试题-可删除", token=tok):
    api("DELETE", "/api/admin/cards/%s" % c["id"], None, tok)
for q0 in api("GET", "/api/admin/questions?kw=转换测试题-可删除", token=tok):
    api("DELETE", "/api/admin/questions/%s" % q0["id"], None, tok)
for g in api("GET", "/api/admin/groups", token=tok):
    if g["name"] == "转换测试":
        api("DELETE", "/api/admin/groups/%s" % g["id"], None, tok)

q = api("POST", "/api/admin/questions", {
    "direction": "Java", "qType": 0, "category": "转换测试", "title": "转换测试题-可删除",
    "answer": "答案正文", "followups": "追问1", "pitfalls": "踩坑1", "difficulty": "基础"}, tok)
qid = q["id"]

# 1) 题库 → 知识库
c = api("POST", "/api/admin/content/convert", {
    "sourceKind": "question", "sourceId": qid, "targetKind": "card",
    "question": {"direction": "Java", "category": "转换测试", "title": "转换测试题-可删除",
                 "answer": "答案正文", "followups": "追问1", "pitfalls": "踩坑1", "difficulty": "基础"}}, tok)
check("题→卡：正面=题干", c["front"] == "转换测试题-可删除")
check("题→卡：背面含答案/追问/踩坑", all(s in (c["back"] or "") for s in ("答案正文", "追问1", "踩坑1")))
check("题→卡：cardType=0", c["cardType"] == 0)
check("题→卡：源题已删除", api("GET", "/api/admin/questions?kw=转换测试题-可删除", token=tok) == [])
gid = c["groupId"]
groups = api("GET", "/api/admin/groups", token=tok)
check("题→卡：按分类建卡组", any(g["id"] == gid and g["name"] == "转换测试" for g in groups))

# 2) 知识库 → 场景题
q2 = api("POST", "/api/admin/content/convert", {
    "sourceKind": "card", "sourceId": c["id"], "targetKind": "scenario",
    "card": {"groupId": gid, "front": c["front"], "back": c["back"], "tags": ""}}, tok)
check("卡→场景题：qType=1", q2["qType"] == 1)
check("卡→场景题：分类=卡组名", q2["category"] == "转换测试")
check("卡→场景题：答案=背面", q2["answer"] == c["back"])

# 3) 场景题 → 项目卡
c2 = api("POST", "/api/admin/content/convert", {
    "sourceKind": "scenario", "sourceId": q2["id"], "targetKind": "projectCard",
    "question": {"direction": "Java", "category": "转换测试", "title": q2["title"],
                 "answer": q2["answer"], "followups": "", "pitfalls": "", "difficulty": "开放"}}, tok)
check("场景→项目卡：cardType=1", c2["cardType"] == 1)
check("场景→项目卡：答案落「方案」", "答案正文" in (c2["projSolution"] or ""))

# 4) 项目卡 → 题库
q3 = api("POST", "/api/admin/content/convert", {
    "sourceKind": "projectCard", "sourceId": c2["id"], "targetKind": "question",
    "card": {"groupId": gid, "front": c2["front"], "projSolution": c2["projSolution"], "tags": ""}}, tok)
check("项目卡→题库：qType=0", q3["qType"] == 0)
check("项目卡→题库：五段拼答案带标签", "【方案】" in (q3["answer"] or ""))

# 5) 同表换类型（PUT qType）
api("PUT", "/api/admin/questions/%s" % q3["id"], {
    "direction": "Java", "qType": 1, "category": "转换测试", "title": q3["title"],
    "answer": q3["answer"], "difficulty": "开放"}, tok)
row = [r for r in api("GET", "/api/admin/questions?type=1&kw=转换测试题-可删除", token=tok)]
check("同表换类型：题库→场景题", len(row) == 1 and row[0]["qType"] == 1)

# 清理
api("DELETE", "/api/admin/questions/%s" % q3["id"], None, tok)
api("DELETE", "/api/admin/groups/%s" % gid, None, tok)
check("测试数据已清理", api("GET", "/api/admin/questions?kw=转换测试题-可删除", token=tok) == [])

print("\n===== %d passed / %d failed =====" % (ok, bad))
sys.exit(1 if bad else 0)
