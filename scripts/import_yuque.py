#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
从「已登录 Chrome」的语雀页面，批量提取《Hollis Java八股文》全部问答，存为 JSON，并可导入知行。

前置条件：
  - 本机 Chrome 已登录语雀，且打开了该知识库任一页面；
  - Chrome 已开启「查看 → 开发者 → 允许 Apple 事件中的 JavaScript」。

用法：
  python3 scripts/import_yuque.py                      # 提取全部问答 → 存 JSON（不写知行）
  python3 scripts/import_yuque.py --limit 20           # 只提取前 20 篇（试跑）
  python3 scripts/import_yuque.py --apply              # 提取并导入知行（面试题 / 项目场景题）
  python3 scripts/import_yuque.py --book-id 65362355 --out /tmp/hollis.json

实现要点：
  列表  GET  https://www.yuque.com/api/books/{book_id}/docs?limit=2000
  正文  GET  https://www.yuque.com/api/docs/{slug}?book_id={book_id}   → data.content(lake HTML)
  lake 是语雀自有的 HTML 变体，用页面 DOMParser 转纯文本。
"""
import argparse
import json
import os
import re
import subprocess
import sys
import urllib.error
import urllib.request

BOOK_ID = '65362355'
DEFAULT_OUT = os.path.expanduser('~/Java/project/zhixing/data/hollis_baqu.json')

# ---------------- 通过 Chrome AppleScript 执行 JS ----------------

def chrome_js(code):
    lit = json.dumps(code, ensure_ascii=False)
    r = subprocess.run(
        ['osascript', '-e',
         'tell application "Google Chrome" to execute active tab of front window javascript ' + lit],
        capture_output=True, text=True)
    if r.returncode != 0:
        raise RuntimeError((r.stderr or r.stdout).strip()[:400])
    return r.stdout.strip()


JS_FETCH_LIST = '''
(function(){
  function get(u){var x=new XMLHttpRequest();x.open("GET",u,false);x.send();return x.responseText;}
  var j = JSON.parse(get("https://www.yuque.com/api/books/__BOOK_ID__/docs?limit=2000"));
  var ds = (j.data||[]).filter(function(d){return (d.title||"").indexOf("✅")===0;})
                       .map(function(d){return {title:d.title, slug:d.slug, id:d.id};});
  return JSON.stringify(ds);
})()
'''

JS_FETCH_BATCH = '''
(function(){
  function get(u){var x=new XMLHttpRequest();x.open("GET",u,false);x.send();return x.responseText;}
  function lakeText(lake){
    var doc = new DOMParser().parseFromString(lake, "text/html");
    var blocks = doc.body.querySelectorAll("h1,h2,h3,h4,p,li,pre,blockquote,tr");
    var out = [];
    blocks.forEach(function(b){
      var t = (b.textContent||"").replace(/\\u200b/g,"").trim();
      if(!t) return;
      if(/^H[1-6]$/.test(b.tagName)) out.push("## "+t);
      else if(b.tagName==="LI") out.push("- "+t);
      else out.push(t);
    });
    var txt = out.join("\\n").replace(/\\n{3,}/g,"\\n\\n").trim();
    txt = txt.replace(/^## 典型回答\\n*/, "");
    return txt;
  }
  var slugs = __SLUGS__;
  var rows = [];
  for(var i=0;i<slugs.length;i++){
    try{
      var d = JSON.parse(get("https://www.yuque.com/api/docs/"+slugs[i]+"?book_id=__BOOK_ID__")).data;
      rows.push({title:d.title, slug:d.slug, answer: lakeText(d.content||"")});
    }catch(e){
      rows.push({title:slugs[i], slug:slugs[i], answer:"", __err__:String(e).slice(0,80)});
    }
  }
  return JSON.stringify(rows);
})()
'''


def fetch_list(book_id):
    return json.loads(chrome_js(JS_FETCH_LIST.replace('__BOOK_ID__', book_id)))


def fetch_batch(book_id, slugs):
    code = JS_FETCH_BATCH.replace('__BOOK_ID__', book_id).replace('__SLUGS__', json.dumps(slugs))
    return json.loads(chrome_js(code))


# ---------------- 分类（导入知行用） ----------------

SCENARIO_RE = re.compile(r'(如何|怎么|怎样|如果|怎么办|你会怎么|怎么做|如何设计|如何优化|如何排查|如何解决|如何实现|如何保证|如何避免|如何处理|如何选|如何判断|如何定位|扩容|调优|设计一个|设计方案|选型)')

AI_RE = re.compile(r'(AI|大模型|LLM|RAG|Agent|Prompt|向量|Embedding|语义|对话|生成式|Transformer|机器学习|深度学习|神经网络|NLP|AIGC|多模态|微调|SFT|RLHF|LangChain|SpringAI|Loop|Vibe|Harness|Spec)')

CATEGORY_MAP = [
    ('Redis', re.compile(r'(Redis|缓存|穿透|击穿|雪崩|哨兵|主从|持久化|AOF|RDB)')),
    ('MySQL', re.compile(r'(MySQL|SQL|索引|事务|锁|MVCC|主从|分库分表|B\+?树|慢查询|回表|隔离级别)')),
    ('JVM', re.compile(r'(JVM|GC|垃圾回收|内存|类加载|字节码|FullGC|堆|栈|OOM|双亲委派)')),
    ('Spring', re.compile(r'(Spring|Bean|IOC|AOP|事务|依赖注入|循环依赖|Boot|Cloud)')),
    ('并发', re.compile(r'(并发|线程|锁|volatile|synchronized|CAS|AQS|线程池|ThreadLocal|死锁|Future|协程|虚拟线程|并发包)')),
    ('消息队列', re.compile(r'(Kafka|RocketMQ|RabbitMQ|消息队列|MQ|消息积压|消费|生产者|幂等|顺序消息|延时消息)')),
    ('计算机网络', re.compile(r'(HTTP|HTTPS|TCP|UDP|DNS|IP|网络|三次握手|四次挥手|Socket|Netty|粘包|CDN|网关)')),
    ('操作系统', re.compile(r'(操作系统|进程|内存管理|文件系统|IO|epoll|select|零拷贝|内核|用户态)')),
    ('数据结构与算法', re.compile(r'(数据结构|算法|链表|哈希|红黑树|排序|复杂度|B树|跳表|二叉树|堆|栈|队列)')),
    ('容器与云原生', re.compile(r'(Docker|K8s|Kubernetes|容器|Pod|镜像|云原生|微服务|服务发现|注册中心|网关|限流|熔断|降级|分布式)')),
    ('架构设计', re.compile(r'(架构|高并发|高可用|设计模式|分布式|一致性|CAP|BASE|幂等|最终一致|秒杀|亿级|性能优化|可扩展)')),
]


def classify(title):
    t = title.lstrip('✅').strip()
    direction = 'AI产品' if AI_RE.search(t) else 'Java'
    q_type = 1 if SCENARIO_RE.search(t) else 0
    category = '其他'
    for name, pat in CATEGORY_MAP:
        if pat.search(t):
            category = name
            break
    return {'direction': direction, 'q_type': q_type, 'category': category, 'difficulty': '中等'}


# ---------------- 导入知行 ----------------

def http_json(base, method, path, body=None, token=None):
    data = json.dumps(body).encode() if body is not None else None
    req = urllib.request.Request(base + path, data=data, method=method)
    req.add_header('Content-Type', 'application/json')
    if token:
        req.add_header('Authorization', 'Bearer ' + token)
    try:
        with urllib.request.urlopen(req, timeout=60) as r:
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


def push_questions(base, token, items):
    r = http_json(base, 'POST', '/api/admin/questions/import',
                  {'qType': 1, 'dryRun': False, 'items': items}, token=token)
    return r


def main():
    ap = argparse.ArgumentParser(description='提取语雀 Hollis 八股文 → 本地 JSON / 知行')
    ap.add_argument('--book-id', default=BOOK_ID)
    ap.add_argument('--out', default=DEFAULT_OUT)
    ap.add_argument('--limit', type=int, default=0, help='只处理前 N 篇（试跑）')
    ap.add_argument('--batch', type=int, default=60)
    ap.add_argument('--base', default='http://localhost:8080')
    ap.add_argument('--apply', action='store_true', help='导入知行（面试题/项目场景题）')
    args = ap.parse_args()

    print('拉取文档列表…')
    docs = fetch_list(args.book_id)
    if args.limit:
        docs = docs[:args.limit]
    print('待提取 %d 篇 ✅ 问答' % len(docs))

    os.makedirs(os.path.dirname(args.out) or '.', exist_ok=True)
    results = []
    for i in range(0, len(docs), args.batch):
        chunk = docs[i:i + args.batch]
        rows = fetch_batch(args.book_id, [d['slug'] for d in chunk])
        results.extend(rows)
        done = min(i + args.batch, len(docs))
        print('  进度 %d/%d' % (done, len(docs)), flush=True)

    # 去掉空的（删除/无权限等）
    good = [r for r in results if r.get('answer')]
    print('提取成功 %d 篇（空 %d 篇）' % (len(good), len(results) - len(good)))

    with open(args.out, 'w', encoding='utf-8') as f:
        json.dump(good, f, ensure_ascii=False, indent=1)
    print('已存 JSON → %s' % args.out)

    if args.apply:
        user = os.environ.get('ADMIN_USERNAME', 'admin')
        password = os.environ.get('ADMIN_INIT_PASSWORD', '19950815')
        login = http_json(args.base, 'POST', '/api/auth/login', {'username': user, 'password': password})
        if login.get('code') != 0 or not login.get('data'):
            print('登录知行失败：', login.get('msg'))
            return
        token = login['data']['token']

        items = []
        for r in good:
            meta = classify(r['title'])
            items.append({
                'qType': meta['q_type'],
                'direction': meta['direction'],
                'category': meta['category'],
                'title': r['title'],
                'answer': r['answer'],
                'difficulty': meta['difficulty'],
            })
        print('开始导入知行（共 %d 条，面试题 q_type=0 / 项目场景题 q_type=1）…' % len(items))
        for i in range(0, len(items), 500):
            r = push_questions(args.base, token, items[i:i + 500])
            d = r.get('data') or {}
            print('  第 %d~%d 批：共 %s 成功 %s 失败 %s' % (
                i + 1, min(i + 500, len(items)), d.get('total'), d.get('success'), d.get('fail')))
        print('导入完成。')


if __name__ == '__main__':
    main()
