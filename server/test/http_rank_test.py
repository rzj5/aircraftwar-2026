#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
实验五 · HTTP 8080 云排行榜自测（标准库 urllib，输出 ASCII，中文结果写 UTF-8 文件）。

覆盖：
  1) POST {"name":"test","score":100} → 200
  2) GET → 含该条的数组，按 score 降序
  3) POST 中文名 → 往返不乱码
  4) 非法请求 → 400
  5) 响应头 Content-Type: application/json; charset=utf-8
  6) 落盘文件存在且格式为 name,score
  7) ?limit=N 生效

注意：GET 只返回前 20 条。为了让断言不受其它测试（并发压测会灌入大量高分）
影响，这里上传用足够高的分数（9xxxxxx），保证一定落在前 20 内。
"""
import json
import os
import sys
import urllib.error
import urllib.request

BASE = sys.argv[1] if len(sys.argv) > 1 else "http://127.0.0.1:8080"
URL = BASE + "/api/ranks"
RANKS_FILE = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "ranks.txt")

# 用高位分数，避免被并发测试的历史数据挤出前 20
SCORE_TEST = 9000001
SCORE_CN = 9000002

results = []


def check(name, ok, detail=""):
    results.append(ok)
    print(("[PASS] " if ok else "[FAIL] ") + name + (("  -> " + detail) if detail else ""))


def header(headers, name):
    """HTTP 头大小写不敏感（JDK HttpServer 会回 Content-type）。"""
    for k, v in headers.items():
        if k.lower() == name.lower():
            return v
    return ""


def request(method, body=None, url=URL):
    data = None
    headers = {}
    if body is not None:
        data = json.dumps(body, ensure_ascii=False).encode("utf-8")
        headers["Content-Type"] = "application/json"
    req = urllib.request.Request(url, data=data, headers=headers, method=method)
    try:
        with urllib.request.urlopen(req, timeout=10) as resp:
            return resp.status, dict(resp.headers), resp.read().decode("utf-8")
    except urllib.error.HTTPError as e:
        return e.code, dict(e.headers), e.read().decode("utf-8")


def main():
    print("=== HTTP rank server self-test against %s ===" % URL)

    status, headers, body = request("POST", {"name": "test", "score": SCORE_TEST})
    check("POST /api/ranks -> 200", status == 200, "status=%d body=%s" % (status, body))
    ct = header(headers, "Content-Type")
    check("POST content-type json+utf8",
          "application/json" in ct and "charset=utf-8" in ct.lower(), ct)

    status, headers, body = request("GET")
    check("GET /api/ranks -> 200", status == 200, "status=%d" % status)
    ct = header(headers, "Content-Type")
    check("GET content-type json+utf8",
          "application/json" in ct and "charset=utf-8" in ct.lower(), ct)
    try:
        arr = json.loads(body)
        ok = isinstance(arr, list) and any(
            isinstance(x, dict) and x.get("name") == "test" and x.get("score") == SCORE_TEST for x in arr)
    except ValueError:
        arr, ok = None, False
    check("GET body is JSON array containing test/%d" % SCORE_TEST, ok, body[:200])

    if isinstance(arr, list) and len(arr) > 1:
        scores = [x["score"] for x in arr]
        check("GET array sorted by score DESC", scores == sorted(scores, reverse=True), str(scores[:10]))
    else:
        check("GET array sorted by score DESC", True, "only %d item(s), trivial" % (len(arr) if arr else 0))

    check("GET array length <= 20", isinstance(arr, list) and len(arr) <= 20, "len=%d" % (len(arr) if arr else -1))

    # ?limit
    status, _, body = request("GET", url=URL + "?limit=3")
    try:
        arr3 = json.loads(body)
        ok = status == 200 and isinstance(arr3, list) and len(arr3) <= 3
    except ValueError:
        arr3, ok = None, False
    check("GET ?limit=3 honoured", ok, "len=%d" % (len(arr3) if isinstance(arr3, list) else -1))

    # 中文往返
    status, _, body = request("POST", {"name": "胡欢欢", "score": SCORE_CN})
    check("POST chinese name -> 200", status == 200, "status=%d" % status)
    status, _, body = request("GET")
    arr2 = json.loads(body)
    check("chinese name round-trips without mojibake",
          any(x.get("name") == "胡欢欢" and x.get("score") == SCORE_CN for x in arr2),
          body[:300])
    check("new top score ranks first", arr2 and arr2[0].get("name") == "胡欢欢",
          json.dumps(arr2[:2], ensure_ascii=True))

    # 非法请求
    status, _, body = request("POST", {"name": "", "score": 10})
    check("POST empty name -> 400", status == 400, "status=%d" % status)
    status, _, body = request("POST", {"name": "x"})
    check("POST missing score -> 400", status == 400, "status=%d" % status)

    # 落盘
    path = os.path.abspath(RANKS_FILE)
    exists = os.path.isfile(path)
    check("ranks.txt persisted", exists, path)
    if exists:
        with open(path, "r", encoding="utf-8") as f:
            text = f.read()
        check("ranks.txt uses name,score lines",
              "胡欢欢,%d" % SCORE_CN in text and "test,%d" % SCORE_TEST in text,
              repr(text.strip().splitlines()[:4]))

    passed = sum(1 for x in results if x)
    total = len(results)
    print("---")
    print("RESULT: %d/%d checks passed" % (passed, total))
    return 0 if passed == total else 1


if __name__ == "__main__":
    try:
        sys.exit(main())
    except Exception as exc:  # noqa: BLE001
        print("[ERROR] " + repr(exc))
        sys.exit(2)
