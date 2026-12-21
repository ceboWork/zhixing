#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""题库分类清洗：合并导入脚本误抽的假分类，并把「其他」按标题关键词二次归类。

用法：
  python3 scripts/normalize_categories.py            # dry-run，只打印归类清单 + 写报告
  python3 scripts/normalize_categories.py --apply    # 调 PUT /api/admin/questions/{id} 回写
  python3 scripts/normalize_categories.py --rollback scripts/out/category_changes.json

分类是「池内生效」的：某题改成什么分类，只取决于它的标题关键词与方向，不看现有分类，
因此可重复执行（幂等）。回写走整行 PUT，脚本会把原行所有字段一并回传，避免清空答案/追问/踩坑点。
"""
import argparse
import json
import os
import re
import sys
import urllib.request

BASE = "http://localhost:8080"
ADMIN = ("admin", "19950815")
OTHER = "其他"
OUT_DEFAULT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "out", "category_changes.json")

# 方向即分类：AI 产品岗的题不再按技术词拆
BY_DIRECTION = {"AI产品": "AI产品"}

# 已经归类正确的标签一律保留（含从 docx 项目段落导入的能源云/虚拟电厂/设备侧协议），
# 只重扫「其他 / 空 / 假分类」三类，避免把人工与脚本整理过的结果冲掉。
CANONICAL = {
    "Java基础", "集合", "并发", "JVM", "Spring", "MySQL", "Redis", "消息队列",
    "计算机网络", "操作系统", "数据结构与算法", "容器与云原生", "架构设计", "AI产品",
    "虚拟电厂", "能源云", "设备侧协议",
}
# 导入脚本按关键词误抽出来的假分类：非 AI 方向时按标题重判
JUNK = {"基础", "应用", "使用", "表达", "分布式", "网络", "其他", "", None}

# 按优先级从上到下命中即止（越靠前越具体）
RULES = [
    # 项目类（场景题的主轴）
    ("虚拟电厂", r"虚拟电厂|VPP|聚合|需求响应|削峰填谷|现货|出清|容量补偿|辅助服务|申报"),
    ("能源云", r"能源云|光伏|风电|储能|电站|负荷|用能|碳排放|绿电|售电|电力|台区|抄表"),
    ("设备侧协议", r"Modbus|IEC\s*10[34]|104|MQTT|OPC|点表|网关|遥测|遥信|采集|通信协议|协议栈|边缘|DTU|硬件"),
    # 技术类
    ("MySQL", r"MySQL|InnoDB|MyISAM|索引|事务|隔离级别|MVCC|binlog|redo|undo|慢查询|执行计划|分库分表|Sharding|分片策略|表锁|行锁|间隙锁|自增主键"),
    ("Redis", r"Redis|缓存|穿透|击穿|雪崩|RDB|AOF|哨兵|Cluster|跳表|zset|持久化|淘汰策略"),
    ("消息队列", r"Kafka|RocketMQ|RabbitMQ|消息队列|\bMQ\b|生产者|消费者|削峰|解耦|重复消费|顺序消息|死信"),
    ("JVM", r"\bJVM\b|垃圾回收|\bGC\b|堆内存|方法区|类加载|\bOOM\b|CPU\s*飙高|jstack|jmap|jstat|逃逸分析|JIT|GC\s*调优|新生代|老年代"),
    ("Spring", r"Spring|IoC|AOP|\bBean\b|循环依赖|自动装配|@Transactional|Spring\s*MVC|Spring\s*Boot|Spring\s*Cloud|MyBatis|持久层"),
    ("并发", r"线程池|volatile|synchronized|\bCAS\b|\bAQS\b|ReentrantLock|原子类|ThreadLocal|Callable|CompletableFuture|死锁|并发|多线程|\b锁\b|读写锁|CountDownLatch"),
    ("容器与云原生", r"Docker|K8s|Kubernetes|容器|镜像|\bPod\b|云原生|Ingress|Helm|Service\s*Mesh|部署架构"),
    ("计算机网络", r"HTTPS|HTTP|TCP|UDP|DNS|拥塞|三次握手|四次挥手|OSI|跨域|Cookie|Token 认证|网络"),
    ("操作系统", r"进程|协程|系统调用|虚拟内存|页面置换|中断|Linux|epoll|select|poll|IO\s*多路复用|\bCPU\b|Load|用户态|内核态|文件描述符"),
    ("数据结构与算法", r"算法|排序|二分|动态规划|递归|链表|二叉树|\bB\+?树\b|\bB树\b|跳表|图论|时间复杂度|空间复杂度|数据结构|LeetCode|布隆过滤器|\bLRU\b|\bLFU\b"),
    ("架构设计", r"架构|微服务|分布式|CAP|BASE|幂等|一致性|最终一致|熔断|限流|降级|高可用|高并发|Dubbo|Zookeeper|Nacos|Eureka|Feign|Ribbon|Gateway|RPC|Seata|TCC|注册中心|配置中心|设计模式|领域驱动|\bDDD\b|\bQPS\b|负载均衡|分库|分表|中间件|\bSLA\b|\bp9[059]\b|压测|异地多活|脑裂|冷备|热备|暖备|数据倾斜|读写分离|泛化调用|预热|定时任务|xxl-?job|PowerJob|时间轮|quartz|漏桶|令牌桶"),
    ("集合", r"HashMap|ConcurrentHashMap|Hashtable|ArrayList|LinkedList|TreeMap|TreeSet|HashSet|fail-fast|fail-safe|Iterator|集合|队列\s*$"),
    ("Java基础", r"String\b|StringBuilder|JDK|JRE|BigDecimal|Maven|Git\b|SVN|POI|反射|注解|泛型|序列化|深拷贝|浅拷贝|异常|IO 流|NIO|BIO|AIO|SPI|final|static|内部类|接口.{0,4}抽象类|重载|重写|字符集|编码|枚举|\bJava.{0,6}(基础|特点|机制|区别)"),
]
COMPILED = [(name, re.compile(pat, re.IGNORECASE)) for name, pat in RULES]


def classify(direction, current, title):
    """已归类（CANONICAL）的保持不动；假分类与「其他」按方向、标题关键词重判。"""
    if current in CANONICAL:
        return current
    if direction in BY_DIRECTION:
        return BY_DIRECTION[direction]
    text = title or ""
    for name, rx in COMPILED:
        if rx.search(text):
            return name
    return OTHER


def api(method, path, body=None, token=None):
    data = json.dumps(body).encode() if body is not None else None
    req = urllib.request.Request(BASE + path, data=data, method=method)
    req.add_header("Content-Type", "application/json")
    if token:
        req.add_header("Authorization", "Bearer " + token)
    with urllib.request.urlopen(req) as r:
        return json.loads(r.read().decode())["data"]


def plan_changes(rows):
    changes = []
    for q in rows:
        new = classify(q.get("direction"), q.get("category"), q.get("title"))
        if new != q.get("category"):
            changes.append((q, new))
    return changes


def main():
    global BASE
    ap = argparse.ArgumentParser()
    ap.add_argument("--apply", action="store_true", help="真正回写数据库")
    ap.add_argument("--rollback", metavar="JSON", help="按报告文件还原分类")
    ap.add_argument("--out", default=OUT_DEFAULT)
    ap.add_argument("--base", default=BASE)
    args = ap.parse_args()

    BASE = args.base
    tok = api("POST", "/api/auth/login", {"username": ADMIN[0], "password": ADMIN[1]})["token"]
    rows = api("GET", "/api/admin/questions", token=tok)

    if args.rollback:
        report = json.load(open(args.rollback, encoding="utf-8"))
        by_id = {q["id"]: q for q in rows}
        n = 0
        for c in report["changes"]:
            q = by_id.get(c["id"])
            if q is None:
                continue
            q["category"] = c["from"]
            put(tok, q)
            n += 1
        print("已还原 %d 条" % n)
        return

    changes = plan_changes(rows)
    from collections import Counter
    after = Counter()
    for q in rows:
        after[q["category"]] += 1
    for q, new in changes:
        after[q["category"]] -= 1
        after[new] += 1

    print("== 清洗后分布（%d 题，%d 条需改动）==" % (len(rows), len(changes)))
    for cat, cnt in sorted(after.items(), key=lambda kv: -kv[1]):
        print("   %-16s %d" % (cat, cnt))
    print("\n== 迁移明细（旧 -> 新，取前 30 条样例）==")
    pairs = Counter(("%s→%s" % (q.get("category") or "(空)", new)) for q, new in changes)
    for k, v in pairs.most_common():
        print("   %-34s %d" % (k, v))
    for q, new in changes[:30]:
        print("   [%s|%s] %s  =>  %s" % (q["direction"], q["id"], q["title"][:44], new))

    os.makedirs(os.path.dirname(args.out), exist_ok=True)
    json.dump({"changes": [{"id": q["id"], "from": q.get("category"), "to": new,
                            "title": q["title"][:60]} for q, new in changes]},
              open(args.out, "w", encoding="utf-8"), ensure_ascii=False, indent=1)
    print("\n报告：%s（%d 条）" % (args.out, len(changes)))

    if not args.apply:
        print("dry-run 未写库；确认无误后加 --apply")
        return

    print("\n开始回写…")
    ok = 0
    for q, new in changes:
        q["category"] = new
        put(tok, q)
        ok += 1
        if ok % 100 == 0:
            print("   %d/%d" % (ok, len(changes)))
    print("回写完成 %d 条" % ok)


def put(token, q):
    """整行 PUT：把读到的字段原样带回，只改 category，避免清掉 answer/followups/pitfalls。"""
    body = {
        "direction": q.get("direction"),
        "qType": q.get("qType"),
        "category": q.get("category"),
        "subCategory": q.get("subCategory"),
        "title": q.get("title"),
        "answer": q.get("answer"),
        "followups": q.get("followups"),
        "pitfalls": q.get("pitfalls"),
        "difficulty": q.get("difficulty"),
    }
    api("PUT", "/api/admin/questions/%s" % q["id"], body, token=token)


if __name__ == "__main__":
    sys.exit(main())
