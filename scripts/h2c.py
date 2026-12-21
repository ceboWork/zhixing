#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""dev 环境下通过 H2 控制台执行 SQL 的最小客户端（服务需已启动，仅本地开发用）。

H2 2.x 的控制台表单字段是 name/driver/url/user/password，查询走 query.do?jsessionid=。
"""
import http.cookiejar
import re
import urllib.parse
import urllib.request

BASE = "http://localhost:8080/h2-console"
URL = "jdbc:h2:file:./data/zhixing;MODE=MySQL;DB_CLOSE_ON_EXIT=FALSE"


class H2Console(object):

    def __init__(self, base=BASE, url=URL, user="sa", password=""):
        self.base = base
        self.jar = http.cookiejar.CookieJar()
        self.op = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(self.jar))
        self.sid = ""
        home = self._read("/")
        self.sid = re.search(r"jsessionid=([0-9a-f]+)", home).group(1)
        out = self._read("login.do?jsessionid=" + self.sid,
                         {"name": "", "driver": "org.h2.Driver", "url": url, "user": user, "password": password})
        if "No suitable driver" in out or 'class="error"' in out:
            raise SystemExit("H2 控制台登录失败，确认服务已启动且 spring.h2.console.enabled=true")

    def _read(self, path, fields=None):
        req = urllib.request.Request(self.base + "/" + path,
                                     urllib.parse.urlencode(fields).encode() if fields is not None else None)
        req.add_header("Referer", self.base + "/query.jsp?jsessionid=" + self.sid)
        with self.op.open(req, timeout=30) as r:
            return r.read().decode("utf-8", "replace")

    def query(self, sql):
        """执行 SQL，返回结果页里的单元格文本（写操作返回空列表）。"""
        html = self._read("query.do?jsessionid=" + self.sid, {"sql": sql})
        err = [e for e in re.findall(r'class="error"[^>]*>([^<]{0,200})', html) if e.strip()]
        if err:
            raise SystemExit("SQL 失败 %s -> %s" % (sql, err[:2]))
        return re.findall(r"<td[^>]*>(.*?)</td>", html)

    def scalar(self, sql):
        rows = self.query(sql)
        return rows[0] if rows else None
