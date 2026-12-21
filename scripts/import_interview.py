#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
读取《面试资料汇总.docx》，抽取「项目卡」与「项目场景题」并导入知行（zhixing）。

抽取规则
--------
- 项目卡 ← 文档中「难点 N：xxx」开头的 STAR 故事（Situation/Task/Action/Result），
  映射为：场景钩子(front) = 难点标题，五段 = 背景/我的职责/方案/难点与取舍/结果。
- 项目场景题 ← 文档中「Q…：」开头的问答对，映射为：题干 + 要点清单(answer)。
- 同一标题在「精简版」与「详解版」重复出现时，按内容更全的一版去重。
- 项目边界按「第X部分　项目名」（Heading 1）识别，三个项目各自生成一个卡组。

用法
----
  python3 scripts/import_interview.py                # dry-run：统计 + 预览，不写库
  python3 scripts/import_interview.py --apply        # 实际导入（调管理端 import 接口）
  python3 scripts/import_interview.py --out /tmp/zhixing_interview.json   # 导出 JSON 供人工复核

依赖：python-docx（pip3 install python-docx）
"""
import argparse
import json
import os
import re
import sys
import urllib.error
import urllib.request

try:
    import docx
except ImportError:
    print("缺少 python-docx：pip3 install python-docx", file=sys.stderr)
    sys.exit(2)

# ---------- 正则 ----------
PART_HDR = re.compile(r'^第[一二三四五六七八九十]+部分\s*[　\s]\s*(.+)$')
STAR_HDR = re.compile(r'^难点\s*[0-9一二三四五六七八九十]+\s*[：:]\s*(.+)$')
QA_START = re.compile(r'^Q\s*\d+(?:\.\d+)*\s*[：:]\s*(.+)$')
QA_INLINE = re.compile(r'^(.*?)\s*A\s*[：:]\s*(.*)$')

LABEL = {
    'situation': re.compile(r'^S(?:ituation)?[：:]\s*(.*)$'),
    'task': re.compile(r'^T(?:ask)?[：:]\s*(.*)$'),
    'action': re.compile(r'^A(?:ction)?[：:]\s*(.*)$'),
    'result': re.compile(r'^R(?:esult)?[：:]\s*(.*)$'),
}
TRADEOFF = re.compile(r'(权衡|取舍|代价|换取|牺牲|妥协)')


def is_heading(style):
    return style.startswith('Heading')


def load_paras(path):
    doc = docx.Document(path)
    return [(p.style.name or '', p.text.strip()) for p in doc.paragraphs]


def find_projects(paras):
    projects = []
    cur = None
    for i, (style, text) in enumerate(paras):
        if style == 'Heading 1':
            m = PART_HDR.match(text)
            if m:
                if cur:
                    cur['end'] = i
                cur = {'name': m.group(1).strip(), 'start': i + 1, 'end': None}
                projects.append(cur)
    if cur:
        cur['end'] = len(paras)
    return projects


def project_of(projects, idx):
    for p in projects:
        if p['start'] <= idx < p['end']:
            return p['name']
    return None


def parse_star_block(lines):
    out = {'situation': '', 'task': '', 'action': '', 'result': '', 'tradeoff': ''}
    # 结构化 S/T/A/R 只取「名词解释」之前的部分，避免「面试口语版模板」重复段混入
    cut = len(lines)
    for idx, ln in enumerate(lines):
        if ln.startswith('【名词解释'):
            cut = idx
            break
    body = lines[:cut]

    mode = None
    action_parts = []
    for ln in body:
        m_s = LABEL['situation'].match(ln)
        m_t = LABEL['task'].match(ln)
        m_a = LABEL['action'].match(ln)
        m_r = LABEL['result'].match(ln)
        if m_s:
            mode = None
            if m_s.group(1).strip():
                out['situation'] = m_s.group(1).strip()
        elif m_t:
            mode = None
            if m_t.group(1).strip():
                out['task'] = m_t.group(1).strip()
        elif m_a:
            rest = m_a.group(1).strip()
            if rest:
                action_parts.append(rest)
                mode = None
            else:
                mode = 'action_collect'
        elif m_r:
            mode = None
            if m_r.group(1).strip():
                out['result'] = m_r.group(1).strip()
        elif mode == 'action_collect':
            action_parts.append(ln)
    out['action'] = '\n'.join(a for a in action_parts if a)

    # 难点与取舍：全块的权衡/代价行 + ❌ 陷阱行，排除结构化标签行与【】小节头
    tradeoff_parts = []
    for ln in lines:
        if ln.startswith('【') or ln.startswith('答题骨架') or ln.startswith('必背关键短语'):
            continue
        if any(LABEL[k].match(ln) for k in ('situation', 'task', 'action', 'result')):
            continue
        if TRADEOFF.search(ln) or ln.startswith('❌'):
            tradeoff_parts.append(ln)
    out['tradeoff'] = '\n'.join(dict.fromkeys(t for t in tradeoff_parts if t))
    return out


def extract_stories(paras, projects):
    stories = []
    i, n = 0, len(paras)
    while i < n:
        style, text = paras[i]
        m = STAR_HDR.match(text) if is_heading(style) else None
        if m:
            title = m.group(1).strip()
            j = i + 1
            block = []
            while j < n and not is_heading(paras[j][0]):
                block.append(paras[j][1])
                j += 1
            seg = parse_star_block(block)
            seg['project'] = project_of(projects, i)
            seg['title'] = title
            stories.append(seg)
            i = j
        else:
            i += 1
    return stories


def clean_answer_first(line):
    line = re.sub(r'^A\s*[：:]\s*', '', line)
    line = re.sub(r'^A\s*[（(]', '', line)
    return line


def extract_qa(paras, projects):
    qa = []
    i, n = 0, len(paras)
    while i < n:
        style, text = paras[i]
        m = QA_START.match(text)
        if not m:
            i += 1
            continue
        project = project_of(projects, i)
        q_body = m.group(1).strip()
        inline = QA_INLINE.match(q_body)
        answer_lines = []
        if inline:
            question = inline.group(1).strip()
            a = inline.group(2).strip()
            if a:
                answer_lines.append(a)
        else:
            question = q_body
        j = i + 1
        while j < n:
            s2, t2 = paras[j]
            if is_heading(s2) or QA_START.match(t2):
                break
            t2 = t2.strip()
            if t2.startswith('【名词解释'):
                break
            if t2:
                answer_lines.append(t2)
            j += 1
        if answer_lines and not inline:
            answer_lines[0] = clean_answer_first(answer_lines[0])
        answer_lines = [x for x in answer_lines if x and not x.startswith('【')]
        answer = '\n'.join(answer_lines).strip()
        if answer and question:
            qa.append({'project': project, 'question': question, 'answer': answer})
        i = j
    return qa


def norm(s):
    s = re.sub(r'\s+', '', s or '')
    s = re.sub(r'[（(][^（）()]*[）)]', '', s)
    return s


def dedup(items, key):
    """按 key 去重，保留内容总量更长的一版"""
    best = {}
    for it in items:
        k = norm(key(it))
        size = sum(len(v or '') for v in it.values() if isinstance(v, str))
        if k not in best or size > best[k][0]:
            best[k] = (size, it)
    return [v for _, v in sorted(best.values(), key=lambda x: -x[0])]


def to_cards(stories):
    cards = []
    for s in stories:
        cards.append({
            'project': s['project'],
            'front': s['title'],
            'projBackground': s['situation'],
            'projDuty': s['task'],
            'projSolution': s['action'],
            'projTradeoff': s['tradeoff'],
            'projResult': s['result'],
        })
    return dedup(cards, key=lambda c: c['front'])


def to_questions(qa):
    qs = []
    for q in qa:
        qs.append({
            'project': q['project'],
            'direction': 'Java',
            'title': q['question'],
            'answer': q['answer'],
            'difficulty': '开放',
        })
    return dedup(qs, key=lambda q: q['title'])


# ---------- 推送 ----------

def http_json(base, method, path, body=None, token=None):
    data = json.dumps(body).encode() if body is not None else None
    req = urllib.request.Request(base + path, data=data, method=method)
    req.add_header('Content-Type', 'application/json')
    if token:
        req.add_header('Authorization', 'Bearer ' + token)
    try:
        with urllib.request.urlopen(req, timeout=30) as r:
            raw, status = r.read().decode(), r.status
    except urllib.error.HTTPError as e:
        raw, status = e.read().decode(), e.code
    except Exception as e:
        return {'code': -1, 'msg': str(e), 'data': None}
    try:
        env = json.loads(raw)
    except Exception:
        return {'code': -1, 'msg': raw[:200], 'data': None}
    env.setdefault('data', None)
    return env


def push(base, user, password, cards, questions):
    login = http_json(base, 'POST', '/api/auth/login', {'username': user, 'password': password})
    if login.get('code') != 0 or not login.get('data'):
        print('登录失败：', login.get('msg'))
        return False
    token = login['data']['token']

    groups = http_json(base, 'GET', '/api/admin/groups', token=token).get('data') or []
    by_name = {g['name']: g for g in groups}

    projects = sorted({c['project'] for c in cards} | {q['project'] for q in questions})
    gid_of = {}
    for name in projects:
        if name in by_name:
            gid_of[name] = by_name[name]['id']
        else:
            r = http_json(base, 'POST', '/api/admin/groups',
                          {'direction': 'Java', 'name': name}, token=token)
            if r.get('code') != 0:
                print('建卡组失败', name, r.get('msg'))
                return False
            gid_of[name] = r['data']['id']
            print('新建卡组：', name)

    for name in projects:
        card_items = [{'cardType': 1, 'front': c['front'], 'projBackground': c['projBackground'],
                       'projDuty': c['projDuty'], 'projSolution': c['projSolution'],
                       'projTradeoff': c['projTradeoff'], 'projResult': c['projResult'],
                       'tags': name} for c in cards if c['project'] == name]
        q_items = [{'qType': 1, 'direction': q['direction'], 'category': name,
                    'title': q['title'], 'answer': q['answer'],
                    'followups': '', 'pitfalls': '', 'difficulty': q['difficulty']}
                   for q in questions if q['project'] == name]
        if card_items:
            r = http_json(base, 'POST', '/api/admin/cards/import',
                          {'groupId': gid_of[name], 'cardType': 1, 'dryRun': False, 'items': card_items},
                          token=token)
            print(f"[{name}] 项目卡导入：共 {r['data']['total']} 成功 {r['data']['success']} 失败 {r['data']['fail']}"
                  if r.get('code') == 0 else f"[{name}] 项目卡导入失败：{r.get('msg')}")
        if q_items:
            r = http_json(base, 'POST', '/api/admin/questions/import',
                          {'qType': 1, 'dryRun': False, 'items': q_items}, token=token)
            print(f"[{name}] 场景题导入：共 {r['data']['total']} 成功 {r['data']['success']} 失败 {r['data']['fail']}"
                  if r.get('code') == 0 else f"[{name}] 场景题导入失败：{r.get('msg')}")
    return True


def main():
    ap = argparse.ArgumentParser(description='读取面试资料汇总.docx，导入项目卡与项目场景题到知行')
    ap.add_argument('--docx', default='/Users/cyh/Java/project/面试资料汇总.docx')
    ap.add_argument('--base', default='http://localhost:8080')
    ap.add_argument('--user', default=None)
    ap.add_argument('--password', default=None)
    ap.add_argument('--apply', action='store_true', help='实际导入；默认只预览')
    ap.add_argument('--out', default=None, help='导出 JSON 到指定文件（用于人工复核）')
    args = ap.parse_args()

    paras = load_paras(args.docx)
    projects = find_projects(paras)
    print('识别到项目：', [p['name'] for p in projects])

    stories = extract_stories(paras, projects)
    qa = extract_qa(paras, projects)
    cards = to_cards(stories)
    questions = to_questions(qa)

    print(f"抽取：难点故事 {len(stories)} → 去重后项目卡 {len(cards)}；问答 {len(qa)} → 去重后场景题 {len(questions)}")

    from collections import Counter
    print('项目卡分布：', dict(Counter(c['project'] for c in cards)))
    print('场景题分布：', dict(Counter(q['project'] for q in questions)))

    print('\n—— 项目卡样例（前 2）——')
    for c in cards[:2]:
        print(json.dumps(c, ensure_ascii=False, indent=2)[:1200])
    print('\n—— 场景题样例（前 2）——')
    for q in questions[:2]:
        print(json.dumps(q, ensure_ascii=False, indent=2)[:900])

    if args.out:
        with open(args.out, 'w', encoding='utf-8') as f:
            json.dump({'cards': cards, 'questions': questions}, f, ensure_ascii=False, indent=2)
        print(f'\n已导出 JSON → {args.out}')

    if args.apply:
        user = args.user or os.environ.get('ADMIN_USERNAME', 'admin')
        password = args.password or os.environ.get('ADMIN_INIT_PASSWORD', '19950815')
        print('\n== 开始导入（admin 账号：%s）==' % user)
        push(args.base, user, password, cards, questions)
    else:
        print('\n（预览模式，未写库。确认无误后加 --apply 实际导入。）')


if __name__ == '__main__':
    main()
