#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""知行接口冒烟回归（需要服务已启动，仅 dev/H2 环境可用）。

用一次性账号跑通用户端全部接口，再用 admin 账号跑通管理端读接口与一道题的增改删，
最后删除测试账号与其数据。不校验抽题规则本身（那部分在 scripts/e2e_plan.py）。

用法：python3 scripts/e2e_smoke.py
"""
import datetime
import json
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from collections import Counter

from h2c import H2Console

BASE = "http://localhost:8080"
ADMIN = ("admin", "19950815")
MIN_CATEGORY_SIZE = 6


def covering(admin_token, qtype):
    """有效分类：题量 >= 6 且非「其他」，与 PlanService 全覆盖口径一致"""
    c = Counter()
    for q in api("GET", "/api/admin/questions", token=admin_token):
        if q.get("qType") == qtype:
            c[(q.get("category") or "其他").strip()] += 1
    return {k for k, v in c.items() if k != "其他" and v >= MIN_CATEGORY_SIZE}

ok_count = 0
bad_count = 0


def check(name, ok, detail=""):
    global ok_count, bad_count
    if ok:
        ok_count += 1
    else:
        bad_count += 1
    print("%s %s%s" % ("PASS" if ok else "FAIL", name, ("  " + detail) if detail else ""))
    sys.stdout.flush()


def call(method, path, body=None, token=None):
    data = json.dumps(body).encode() if body is not None else None
    req = urllib.request.Request(BASE + path, data=data, method=method)
    req.add_header("Content-Type", "application/json")
    if token:
        req.add_header("Authorization", "Bearer " + token)
    try:
        with urllib.request.urlopen(req, timeout=30) as r:
            return r.getcode(), json.loads(r.read().decode())
    except urllib.error.HTTPError as e:
        return e.code, json.loads(e.read().decode() or "{}")


def api(method, path, body=None, token=None):
    status, payload = call(method, path, body, token)
    assert status == 200, "%s %s -> HTTP %s" % (method, path, status)
    assert payload.get("code") in (0, 200), "%s %s -> %s" % (method, path, payload)
    return payload["data"]


def expect_reject(name, method, path, body=None, token=None):
    status, payload = call(method, path, body, token)
    blocked = status in (401, 403) or payload.get("code") not in (0, 200, None)
    check(name, blocked, "HTTP %s %s" % (status, payload.get("code")))


def main():
    meta = api("GET", "/api/meta")
    check("元信息接口可用", isinstance(meta, dict) and len(meta) > 0, str(meta)[:80])

    name = "smoke%d" % (int(time.time() * 1000) % 1000000)
    api("POST", "/api/auth/register", {"username": name, "password": "19950815", "nickname": "冒烟账号"})
    auth = api("POST", "/api/auth/login", {"username": name, "password": "19950815"})
    tok = auth["token"]
    check("注册与登录", bool(tok) and auth["username"] == name)
    expect_reject("错误密码登录被拒", "POST", "/api/auth/login",
                  {"username": name, "password": "wrong-pass"})
    expect_reject("无 token 访问被拒", "GET", "/api/today")
    check("当前用户信息", api("GET", "/api/auth/me", token=tok)["username"] == name)

    today = api("GET", "/api/today", token=tok)
    check("今日页字段完整", today["checkinStatus"] == 0 and len(today["week"]) == 7
          and today["habits"], "习惯 %d 项" % len(today["habits"]))
    check("今日页含下一项推荐", today.get("nextItem")
          and today["nextItem"]["pool"] in ("question", "card", "projectQuestion", "projectCard")
          and today["nextItem"]["title"], str(today.get("nextItem"))[:60])
    required = [h for h in today["habits"] if h.get("required") == 1] or today["habits"]
    after = api("POST", "/api/today/habits/%s/toggle" % required[0]["habitId"], {}, tok)
    check("习惯打卡生效", after["lifeDone"] == 1 and any(h["done"] == 1 for h in after["habits"]))
    after = api("POST", "/api/today/habits/%s/toggle" % required[0]["habitId"], {}, tok)
    check("习惯可反选", after["lifeDone"] == 0)

    plan = api("GET", "/api/study/plan", token=tok)
    check("每日计划四池齐全", all(k in plan for k in ("cards", "questions", "projectCards", "projectQuestions")))
    check("计划含分池统计", all(isinstance(plan.get(k), dict) for k in
                          ("cardStat", "questionStat", "projectCardStat", "projectQuestionStat")))
    admin_tok = api("POST", "/api/auth/login", {"username": ADMIN[0], "password": ADMIN[1]})["token"]
    iv_cats = covering(admin_tok, 0)
    sc_cats = covering(admin_tok, 1)
    check("面试题按分类全覆盖", plan["questionTotal"] >= len(iv_cats),
          "questionTotal=%s 有效分类=%d" % (plan["questionTotal"], len(iv_cats)))
    check("场景题按分类全覆盖", plan["projectQuestionTotal"] >= len(sc_cats),
          "projectQuestionTotal=%s 有效分类=%d" % (plan["projectQuestionTotal"], len(sc_cats)))
    check("场景题池只含项目类", sc_cats <= {"虚拟电厂", "能源云", "设备侧协议"}, str(sorted(sc_cats)))
    expect_reject("非法自评级别被拒", "POST", "/api/study/question/grade",
                  {"questionId": plan["questions"][0]["questionId"], "grade": 9}, tok)
    updated = api("POST", "/api/study/card/grade",
                  {"cardId": plan["cards"][0]["cardId"], "grade": 2}, token=tok)
    check("自评后进度更新", updated["cardDone"] == 1 and updated["cardStat"]["newDone"] == 1,
          "cardDone=%s" % updated["cardDone"])
    updated = api("POST", "/api/study/question/grade",
                  {"questionId": plan["questions"][0]["questionId"], "grade": 0}, token=tok)
    check("题目自评后进度更新", updated["questionStat"]["newDone"] == 1)

    queue = api("GET", "/api/study/queue", token=tok)
    kinds = [it["kind"] for it in queue["items"]]
    check("考核队列三段排序", kinds == sorted(kinds, key={"review": 0, "new": 1, "extra": 2}.get))
    check("队列达标线=复习位+新学门槛", queue["checkpoint"] == sum(
        queue[k]["reviewTotal"] + queue[k]["newNeed"] for k in
        ("cardStat", "questionStat", "projectCardStat", "projectQuestionStat")))
    slim = api("POST", "/api/study/question/grade",
               {"questionId": plan["questions"][1]["questionId"], "grade": 2, "slim": True}, token=tok)
    check("slim 自评只回统计", "cards" not in slim and "questionStat" in slim and "checkinStatus" in slim)

    groups = api("GET", "/api/study/groups", token=tok)
    check("卡组列表可用", len(groups) > 0 and groups[0]["cardCount"] >= 0, "%d 个卡组" % len(groups))
    memory = api("GET", "/api/study/cards?type=0&size=200", token=tok)
    project = api("GET", "/api/study/cards?type=1&size=200", token=tok)
    check("卡片浏览按类型隔离",
          all(c["cardType"] == 0 for c in memory["rows"]) and all(c["cardType"] == 1 for c in project["rows"]),
          "知识卡 %d / 项目卡 %d" % (memory["total"], project["total"]))
    check("浏览分页返回总数", memory["total"] >= len(memory["rows"]) and project["total"] >= len(project["rows"]))
    check("卡片按卡组筛选", all(c["groupId"] == groups[0]["id"] for c in
                          api("GET", "/api/study/cards?groupId=%s" % groups[0]["id"], token=tok)["rows"]))
    iv = api("GET", "/api/study/questions?type=0&size=200", token=tok)["rows"]
    sc = api("GET", "/api/study/questions?type=1&size=200", token=tok)["rows"]
    check("题库浏览按类型隔离", all(q["qType"] == 0 for q in iv) and all(q["qType"] == 1 for q in sc),
          "面试题 %d / 场景题 %d" % (len(iv), len(sc)))
    cat = sorted({q["category"] for q in iv if q.get("category")})[0]
    filtered = api("GET", "/api/study/questions?type=0&category=%s" % urllib.parse.quote(cat), token=tok)["rows"]
    check("题库按分类筛选", filtered and all(q["category"] == cat for q in filtered),
          "%s 命中 %d 题" % (cat, len(filtered)))
    check("题库搜索", all("线程" in q["title"] for q in api("GET", "/api/study/questions?kw=%s"
                          % urllib.parse.quote("线程"), token=tok)["rows"]))
    cats = api("GET", "/api/study/categories?type=0", token=tok)
    check("分类选项独立于筛选", len(cats) >= 14 and cat in cats, "%d 类" % len(cats))

    month = api("GET", "/api/calendar/month?ym=%s" % datetime.date.today().strftime("%Y-%m"), token=tok)
    check("月视图返回当月格子", month["ym"] and month["days"], "%d 格" % len(month["days"]))
    day = api("GET", "/api/calendar/day?date=%s" % plan["bizDate"], token=tok)
    check("日详情可回看", day["date"] == str(plan["bizDate"]) and day["habits"] is not None)

    api("PUT", "/api/me/settings", {"dailyQuestionCount": 3, "dailyCardCount": 12,
                                    "dailyProjectCardCount": 5, "dailyProjectQuestionCount": 2,
                                    "dayResetHour": 4}, token=tok)
    setting = api("GET", "/api/me/settings", token=tok)
    check("学习量配置保存", setting["dailyCardCount"] == 12 and setting["dailyQuestionCount"] == 3)
    habit = api("POST", "/api/me/habits", {"name": "冒烟习惯", "icon": "🧪", "required": 0, "remindTime": ""}, token=tok)
    habit = api("PUT", "/api/me/habits/%s" % habit["id"], {"name": "冒烟习惯2", "icon": "🧪", "required": 1,
                                                           "remindTime": "08:00"}, token=tok)
    check("习惯增改", habit["name"] == "冒烟习惯2" and habit["required"] == 1)
    api("DELETE", "/api/me/habits/%s" % habit["id"], None, tok)
    check("习惯删除", all(h["id"] != habit["id"] for h in api("GET", "/api/me/habits", token=tok)))

    templates = api("GET", "/api/me/templates", token=tok)
    check("模版列表可用", templates and templates[0]["items"] is not None, "%d 个模版" % len(templates))
    applied = api("POST", "/api/me/template/%s/apply" % templates[0]["id"], {}, tok)
    check("套用模版覆盖学习量", applied["dailyCardCount"] == templates[0]["dailyCardCount"],
          "dailyCardCount=%s" % applied["dailyCardCount"])
    stats = api("GET", "/api/me/stats", token=tok)
    check("统计接口可用", all(k in stats for k in ("total", "streak", "longest", "learnedCards", "totalCards")), str(stats)[:90])

    expect_reject("普通用户访问管理端被拒", "GET", "/api/admin/questions", token=tok)
    admin = api("POST", "/api/auth/login", {"username": ADMIN[0], "password": ADMIN[1]})["token"]
    check("管理端题库可读", len(api("GET", "/api/admin/questions", token=admin)) > 1000)
    check("管理端卡片可读", len(api("GET", "/api/admin/cards", token=admin)) > 0)
    check("管理端卡组可读", len(api("GET", "/api/admin/groups", token=admin)) > 0)
    check("管理端用户可读", len(api("GET", "/api/admin/users", token=admin)) > 0)
    check("管理端模版可读", len(api("GET", "/api/admin/templates", token=admin)) > 0)
    created = api("POST", "/api/admin/questions", {"direction": "Java", "qType": 0, "category": "冒烟分类",
                                                   "subCategory": "", "title": "冒烟题目-可删除",
                                                   "answer": "答案", "followups": "追问", "pitfalls": "踩坑",
                                                   "difficulty": "中"}, token=admin)
    row = [q for q in api("GET", "/api/admin/questions", token=admin) if q["id"] == created["id"]][0]
    check("管理端新增题目", row["title"] == "冒烟题目-可删除" and row["answer"] == "答案")
    api("PUT", "/api/admin/questions/%s" % row["id"], {"direction": "Java", "qType": 0, "category": "冒烟分类",
                                                       "subCategory": "", "title": "冒烟题目-改",
                                                       "answer": "答案2", "followups": "", "pitfalls": "",
                                                       "difficulty": "易"}, token=admin)
    row = [q for q in api("GET", "/api/admin/questions", token=admin) if q["id"] == row["id"]][0]
    check("管理端修改题目", row["title"] == "冒烟题目-改" and row["answer"] == "答案2")
    api("DELETE", "/api/admin/questions/%s" % row["id"], None, admin)
    check("管理端删除题目", all(q["id"] != row["id"] for q in api("GET", "/api/admin/questions", token=admin)))

    db = H2Console()
    for table in ("question_log", "card_review", "habit_log", "checkin_record",
                  "daily_study_plan", "user_setting", "habit_item"):
        db.query("DELETE FROM %s WHERE user_id = (SELECT id FROM sys_user WHERE username = '%s')" % (table, name))
    db.query("DELETE FROM sys_user WHERE username = '%s'" % name)
    check("测试账号已清理", db.scalar("SELECT COUNT(*) FROM sys_user WHERE username = '%s'" % name) == "0")
    print("\n===== %d passed / %d failed =====" % (ok_count, bad_count))
    return 1 if bad_count else 0


if __name__ == "__main__":
    sys.exit(main())
