#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
实验五 · 并发压力自测：多个客户端同时打分，验证分数不串、不丢、不卡死。

场景：
  - 20 个 HTTP 线程并发 POST 1000 次，验证条数正确、文件可解析
  - 反复 10 轮配对，每轮双方各发 50 条 SCORE，验证转发条数 = 50 且顺序单调
输出全 ASCII。
"""
import json
import socket
import sys
import threading
import time
import urllib.request

HOST = "127.0.0.1"
TCP_PORT = 8888
HTTP_URL = "http://127.0.0.1:8080/api/ranks"

results = []


def check(name, ok, detail=""):
    results.append(ok)
    print(("[PASS] " if ok else "[FAIL] ") + name + (("  -> " + detail) if detail else ""))


def http_post(name, score):
    data = json.dumps({"name": name, "score": score}, ensure_ascii=False).encode("utf-8")
    req = urllib.request.Request(HTTP_URL, data=data, method="POST",
                                 headers={"Content-Type": "application/json"})
    with urllib.request.urlopen(req, timeout=10) as r:
        return r.status


def http_get():
    with urllib.request.urlopen(HTTP_URL, timeout=10) as r:
        return json.loads(r.read().decode("utf-8"))


def http_stress():
    errors = []
    lock = threading.Lock()

    def worker(idx):
        try:
            for k in range(50):
                st = http_post("u%d" % idx, idx * 100 + k)
                if st != 200:
                    with lock:
                        errors.append("status %d" % st)
        except Exception as e:  # noqa: BLE001
            with lock:
                errors.append(repr(e))

    threads = [threading.Thread(target=worker, args=(i,)) for i in range(20)]
    t0 = time.time()
    for t in threads:
        t.start()
    for t in threads:
        t.join()
    elapsed = time.time() - t0
    check("1000 concurrent POSTs all 200", not errors, "; ".join(errors[:3]) or "0 errors")
    print("      (%.2fs, %.0f req/s)" % (elapsed, 1000 / max(elapsed, 0.001)))

    arr = http_get()
    check("GET returns <= 20 after stress", len(arr) <= 20, "len=%d" % len(arr))
    scores = [x["score"] for x in arr]
    check("still sorted DESC after stress", scores == sorted(scores, reverse=True), str(scores[:5]))


class C:
    def __init__(self):
        self.s = socket.create_connection((HOST, TCP_PORT), timeout=10)
        self.s.settimeout(10)
        self.buf = b""

    def send(self, obj):
        self.s.sendall((json.dumps(obj, separators=(",", ":")) + "\n").encode("utf-8"))

    def frame(self):
        while b"\n" not in self.buf:
            chunk = self.s.recv(8192)
            if not chunk:
                raise ConnectionError("closed")
            self.buf += chunk
        line, self.buf = self.buf.split(b"\n", 1)
        return json.loads(line.decode("utf-8"))

    def close(self):
        try:
            self.s.close()
        except OSError:
            pass


def tcp_stress(rounds=10, per_round=50):
    ok_rounds = 0
    for r in range(rounds):
        a, b = C(), C()
        try:
            sa, sb = a.frame(), b.frame()
            if sa.get("player") != 1 or sb.get("player") != 2:
                break
            # 双方各发 per_round 条，读线程同时收
            got_b, got_a = [], []

            def pump(src, dst_list, n):
                for _ in range(n):
                    dst_list.append(src.frame())

            tb = threading.Thread(target=pump, args=(b, got_b, per_round))
            ta = threading.Thread(target=pump, args=(a, got_a, per_round))
            tb.start()
            ta.start()
            for i in range(per_round):
                a.send({"type": "SCORE", "score": 1000 + i})
                b.send({"type": "SCORE", "score": 2000 + i})
            tb.join(timeout=15)
            ta.join(timeout=15)

            b_ok = len(got_b) == per_round and [f["score"] for f in got_b] == [1000 + i for i in range(per_round)]
            a_ok = len(got_a) == per_round and [f["score"] for f in got_a] == [2000 + i for i in range(per_round)]
            if b_ok and a_ok:
                ok_rounds += 1
            else:
                print("      round %d mismatch: a=%d b=%d" % (r, len(got_a), len(got_b)))
        finally:
            a.close()
            b.close()
        time.sleep(0.15)
    check("TCP %d rounds x %d msgs forwarded in order" % (rounds, per_round),
          ok_rounds == rounds, "%d/%d rounds ok" % (ok_rounds, rounds))


def main():
    print("=== concurrency self-test ===")
    http_stress()
    tcp_stress()
    passed = sum(1 for x in results if x)
    print("---")
    print("RESULT: %d/%d checks passed" % (passed, len(results)))
    return 0 if passed == len(results) else 1


if __name__ == "__main__":
    try:
        sys.exit(main())
    except Exception as exc:  # noqa: BLE001
        print("[ERROR] " + repr(exc))
        sys.exit(2)
