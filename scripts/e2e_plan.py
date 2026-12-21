#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""每日推荐与打卡门槛回归（需要服务已启动，仅 dev/H2 环境可用）。

规则：
1) 分类全覆盖：面试题、场景题每日新学位 >= 有效分类数（题量 >= 6 且非「其他」），按分类轮转每类 1 题；
2) 复习必现：上一次自评「忘了/模糊」的题、以及到期的卡，进入次日复习位，复习位另加在新学位额度之上；
3) 打卡门槛：每个池「复习位全清 + 新学位达 60%」，空池豁免。

「次日」用 H2 控制台把测试用户当天的自评记录前移一天并清掉当天计划行，让服务端重抽；
只操作测试用户自己的数据，跑完删除该用户。

用法：python3 scripts/e2e_plan.py
"""
import json
import sys
import time
import urllib.error
import urllib.request
from collections import Counter

from h2c import H2Console

BASE = "http://localhost:8080"
ADMIN = ("admin", "19950815")
MIN_CATEGORY_SIZE = 6
PASS_RATE = 60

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


def api(method, path, body=None, token=None):
    data = json.dumps(body).encode() if body is not None else None
    req = urllib.request.Request(BASE + path, data=data, method=method)
    req.add_header("Content-Type", "application/json")
    if token:
        req.add_header("Authorization", "Bearer " + token)
    try:
        with urllib.request.urlopen(req, timeout=30) as r:
            payload = json.loads(r.read().decode())
    except urllib.error.HTTPError as e:
        raise SystemExit("HTTP %s %s %s -> %s" % (e.code, method, path, e.read().decode()[:300]))
    if payload.get("code") not in (0, 200):
        raise SystemExit("接口异常 %s %s -> %s" % (method, path, payload))
    return payload["data"]


def need(total, percent=PASS_RATE):
    """向上取整的门槛值，与服务端 Math.ceil 对齐"""
    return -(-total * percent // 100)


def covering(admin_token, qtype):
    c = Counter()
    for q in api("GET", "/api/admin/questions", token=admin_token):
        qtype_value = q.get("qType")
        if qtype_value == qtype:
            c[(q.get("category") or "其他").strip()] += 1
    return {k: v for k, v in c.items() if k != "其他" and v >= MIN_CATEGORY_SIZE}


def rows_of(plan, key):
    field = "questionId" if "question" in key.lower() else "cardId"
    return [(r[field], r.get("review") == 1) for r in plan[key]]


def ids(plan, key, only):
    return [i for i, review in rows_of(plan, key)
            if (only == "review") == review]


def review_ids(plan, key):
    return [i for i, review in rows_of(plan, key) if review]


def grade(tok, ids_, value, kind="question"):
    for i in ids_:
        if kind == "question":
            api("POST", "/api/study/question/grade", {"questionId": i, "grade": value}, token=tok)
        else:
            api("POST", "/api/study/card/grade", {"cardId": i, "grade": value}, token=tok)


def new_user(prefix):
    name = "%s%d" % (prefix, int(time.time() * 1000) % 1000000)
    api("POST", "/api/auth/register", {"username": name, "password": "19950815", "nickname": "回归账号"})
    return name, api("POST", "/api/auth/login", {"username": name, "password": "19950815"})["token"]


def finish_habits(tok):
    for row in api("GET", "/api/today", token=tok).get("habits", []):
        if row.get("required") == 1 and row.get("done") != 1:
            api("POST", "/api/today/habits/%s/toggle" % row["habitId"], {}, token=tok)


def drop_user(db, name):
    for table in ("question_log", "card_review", "habit_log", "checkin_record",
                  "daily_study_plan", "user_setting", "habit_item"):
        db.query("DELETE FROM %s WHERE user_id = (SELECT id FROM sys_user WHERE username = '%s')" % (table, name))
    db.query("DELETE FROM sys_user WHERE username = '%s'" % name)


def coverage(plan, key):
    field = "category" if "question" in key.lower() else "groupName"
    return {r.get(field) for r in plan[key] if r.get(field)}


def main():
    admin = api("POST", "/api/auth/login", {"username": ADMIN[0], "password": ADMIN[1]})["token"]
    iv = covering(admin, 0)
    sc = covering(admin, 1)
    print("有效分类：面试题 %d 类 / 场景题 %d 类" % (len(iv), len(sc)))

    name, tok = new_user("planbot")
    print("测试用户：%s" % name)
    plan = api("GET", "/api/study/plan", token=tok)

    check("面试题覆盖全部分类", coverage(plan, "questions") >= set(iv),
          "%d/%d" % (len(coverage(plan, "questions") & set(iv)), len(iv)))
    check("场景题覆盖全部分类", coverage(plan, "projectQuestions") >= set(sc),
          "%d/%d" % (len(coverage(plan, "projectQuestions") & set(sc)), len(sc)))
    check("面试题量不低于分类数", plan["questionTotal"] >= len(iv),
          "%s vs %d" % (plan["questionTotal"], len(iv)))
    check("场景题量不低于分类数", plan["projectQuestionTotal"] >= len(sc),
          "%s vs %d" % (plan["projectQuestionTotal"], len(sc)))
    check("知识卡量=配额", plan["cardTotal"] == 10, "cardTotal=%s" % plan["cardTotal"])
    check("知识卡跨卡组抽取", len(coverage(plan, "cards")) >= 3, "%d 个卡组" % len(coverage(plan, "cards")))
    check("项目卡跨卡组抽取", len(coverage(plan, "projectCards")) >= 1, "%d 个卡组" % len(coverage(plan, "projectCards")))
    per_cat = Counter(r["category"] for r in plan["questions"] if r.get("category"))
    check("每个分类最多 1 题", max(per_cat.values() or [0]) <= 1, "最多 %d 题" % max(per_cat.values() or [0]))
    check("当日计划稳定不漂移",
          [r["questionId"] for r in api("GET", "/api/study/plan", token=tok)["questions"]]
          == [r["questionId"] for r in plan["questions"]])
    check("无历史时不设复习位",
          not any(review_ids(plan, k) for k in ("questions", "projectQuestions", "cards", "projectCards")))
    stat = plan["cardStat"]
    check("返回分池复习/新学统计", stat["newTotal"] == plan["cardTotal"] and stat["reviewTotal"] == 0, str(stat))
    check("新学门槛=60% 向上取整", stat["newNeed"] == need(plan["cardTotal"]),
          "total=%s need=%s" % (plan["cardTotal"], stat["newNeed"]))

    # 制造自评历史：2 道面试题（忘/模糊）、1 道场景题（忘）、1 道记牢、2 张忘卡
    api("POST", "/api/study/question/grade", {"questionId": plan["questions"][0]["questionId"], "grade": 0}, token=tok)
    api("POST", "/api/study/question/grade", {"questionId": plan["questions"][1]["questionId"], "grade": 1}, token=tok)
    api("POST", "/api/study/question/grade", {"questionId": plan["projectQuestions"][0]["questionId"], "grade": 0}, token=tok)
    strong = plan["questions"][2]["questionId"]
    api("POST", "/api/study/question/grade", {"questionId": strong, "grade": 2}, token=tok)
    weak_cards = [plan["cards"][0]["cardId"], plan["cards"][1]["cardId"]]
    grade(tok, weak_cards, 0, "card")

    db = H2Console()
    uid = db.scalar("SELECT id FROM sys_user WHERE username = '%s'" % name)
    db.query("UPDATE question_log SET biz_date = DATEADD('DAY', -1, biz_date) WHERE user_id = %s" % uid)
    db.query("UPDATE card_review SET biz_date = DATEADD('DAY', -1, biz_date), "
             "due_date = DATEADD('DAY', -1, due_date) WHERE user_id = %s" % uid)
    db.query("DELETE FROM daily_study_plan WHERE user_id = %s" % uid)

    p2 = api("GET", "/api/study/plan", token=tok)
    review_q = review_ids(p2, "questions")
    check("昨日「忘了/模糊」面试题今日重现",
          set([plan["questions"][0]["questionId"], plan["questions"][1]["questionId"]]) <= set(review_q),
          "复习位 %s" % review_q)
    check("昨日「忘了」场景题今日重现",
          set([plan["projectQuestions"][0]["questionId"]]) <= set(review_ids(p2, "projectQuestions")),
          "复习位 %s" % review_ids(p2, "projectQuestions"))
    check("「记牢」的题不进复习位", strong not in review_q and strong not in review_ids(p2, "projectQuestions"))
    check("到期知识卡进复习位", set(weak_cards) <= set(review_ids(p2, "cards")),
          "复习位 %s" % review_ids(p2, "cards"))
    check("复习另加不挤占新学额度",
          p2["questionStat"]["newTotal"] >= len(iv)
          and p2["questionTotal"] == p2["questionStat"]["newTotal"] + p2["questionStat"]["reviewTotal"],
          "new=%s review=%s total=%s" % (p2["questionStat"]["newTotal"], p2["questionStat"]["reviewTotal"],
                                         p2["questionTotal"]))
    check("复习后分类仍全覆盖", coverage(p2, "questions") >= set(iv),
          "%d/%d" % (len(coverage(p2, "questions") & set(iv)), len(iv)))
    check("复习位有上限", p2["questionStat"]["reviewTotal"] <= max(len(iv), 1),
          "reviewTotal=%s" % p2["questionStat"]["reviewTotal"])
    seq = [r.get("review") == 1 for r in p2["questions"]]
    check("计划行复习位排最前（顺序不丢失）", seq == sorted(seq, reverse=True))
    check("计划行带必做标记", all(r.get("required") in (0, 1) for r in p2["questions"]))

    q = api("GET", "/api/study/queue", token=tok)
    kinds = [it["kind"] for it in q["items"]]
    check("队列三段确定性排序", kinds == sorted(kinds, key={"review": 0, "new": 1, "extra": 2}.get))
    need_sum = sum(p2[k]["reviewTotal"] + p2[k]["newNeed"] for k in
                   ("cardStat", "questionStat", "projectCardStat", "projectQuestionStat"))
    check("checkpoint=复习位+新学门槛", q["checkpoint"] == need_sum,
          "%s vs %s" % (q["checkpoint"], need_sum))
    check("队列必做标记一致",
          all(it["required"] == (1 if it["kind"] in ("review", "new") else 0) for it in q["items"]))
    check("队列覆盖计划全部项",
          len(q["items"]) == sum(len(p2[k]) for k in ("cards", "questions", "projectCards", "projectQuestions")))
    q1 = api("GET", "/api/study/queue?pool=question", token=tok)
    check("分池队列只含该池",
          all(it["pool"] == "question" for it in q1["items"]) and len(q1["items"]) == len(p2["questions"]))

    finish_habits(tok)
    for key in ("questions", "projectQuestions"):
        grade(tok, ids(p2, key, "new"), 2)
    for key in ("cards", "projectCards"):
        grade(tok, ids(p2, key, "new"), 2, "card")
    pending = ids(p2, "questions", "review")[:1]
    for key in ("questions", "projectQuestions"):
        grade(tok, [i for i in ids(p2, key, "review") if i not in pending], 1)
    for key in ("cards", "projectCards"):
        grade(tok, ids(p2, key, "review"), 1, "card")
    status = api("GET", "/api/today", token=tok)["checkinStatus"]
    check("复习未全清不算完整打卡", status == 1, "status=%s" % status)
    grade(tok, pending, 0)
    check("复习全清后达成完整打卡", api("GET", "/api/today", token=tok)["checkinStatus"] == 2)

    # 只留面试题池，验证 60% 边界
    name2, tok2 = new_user("floorbot")
    api("PUT", "/api/me/settings", {"dailyQuestionCount": 2, "dailyCardCount": 0,
                                    "dailyProjectCardCount": 0, "dailyProjectQuestionCount": 0,
                                    "dayResetHour": 4}, token=tok2)
    db.query("DELETE FROM daily_study_plan WHERE user_id = (SELECT id FROM sys_user WHERE username = '%s')" % name2)
    p3 = api("GET", "/api/study/plan", token=tok2)
    check("配额设 0 的池自动豁免",
          p3["cardTotal"] == 0 and p3["projectCardTotal"] == 0 and p3["projectQuestionTotal"] == 0
          and p3["questionTotal"] >= len(iv), "questionTotal=%s" % p3["questionTotal"])
    finish_habits(tok2)
    quota = need(p3["questionTotal"])
    new_ids = ids(p3, "questions", "new")
    grade(tok2, new_ids[:quota - 1], 2)
    check("新学差 1 题不算完整打卡",
          api("GET", "/api/today", token=tok2)["checkinStatus"] != 2, "need=%s" % quota)
    grade(tok2, new_ids[quota - 1:quota], 2)
    check("新学刚好达 60% 即完整打卡", api("GET", "/api/today", token=tok2)["checkinStatus"] == 2)

    drop_user(db, name)
    drop_user(db, name2)
    print("测试用户已清理")
    print("\n===== %d passed / %d failed =====" % (ok_count, bad_count))
    return 1 if bad_count else 0


if __name__ == "__main__":
    sys.exit(main())
