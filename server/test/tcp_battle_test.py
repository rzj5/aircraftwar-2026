#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
实验五 · TCP 8888 联机对战服务端自测（只用标准库，输出全 ASCII，避免 Windows 控制台编码问题）。

覆盖：
  1) 两人配对 → 各收到 START(player=1/2)
  2) 一方发 SCORE → 另一方收到 SCORE，且发送方自己不收到回显
  3) 第三人连接 → 收到 ROOM_FULL 并被服务端关闭
  4) 两方 DEAD → 双方收到 GAMEOVER（scores / winner）
  5) 同分 → winner=0
  6) 一方 QUIT → 另一方收到 OPPONENT_LEFT

用法： python tcp_battle_test.py [host] [port]
"""
import json
import socket
import sys
import time

HOST = sys.argv[1] if len(sys.argv) > 1 else "127.0.0.1"
PORT = int(sys.argv[2]) if len(sys.argv) > 2 else 8888
TIMEOUT = 5.0

results = []


def check(name, ok, detail=""):
    results.append((name, ok, detail))
    print(("[PASS] " if ok else "[FAIL] ") + name + (("  -> " + detail) if detail else ""))


class Client:
    def __init__(self, tag):
        self.tag = tag
        self.sock = socket.create_connection((HOST, PORT), timeout=TIMEOUT)
        self.sock.settimeout(TIMEOUT)
        self.buf = b""

    def send(self, obj):
        line = json.dumps(obj, ensure_ascii=False, separators=(",", ":")) + "\n"
        self.sock.sendall(line.encode("utf-8"))

    def recv_frame(self, timeout=TIMEOUT):
        """按 \\n 分帧读一行 JSON。"""
        deadline = time.time() + timeout
        while b"\n" not in self.buf:
            self.sock.settimeout(max(0.1, deadline - time.time()))
            chunk = self.sock.recv(4096)
            if not chunk:
                raise ConnectionError("server closed connection")
            self.buf += chunk
            if time.time() > deadline:
                raise TimeoutError("timeout waiting for a frame")
        line, self.buf = self.buf.split(b"\n", 1)
        return json.loads(line.decode("utf-8"))

    def expect_silence(self, seconds=0.6):
        """确认这段时间内没有新报文（用于验证发送方不回显）。"""
        self.sock.settimeout(seconds)
        try:
            chunk = self.sock.recv(4096)
        except socket.timeout:
            return True
        if not chunk:
            return False
        self.buf += chunk
        return b"\n" not in self.buf

    def close(self):
        try:
            self.sock.close()
        except OSError:
            pass


def main():
    print("=== TCP battle server self-test against %s:%d ===" % (HOST, PORT))

    # START 只在两人到齐时才广播，所以两个客户端都要先连上，再读帧
    c1 = Client("c1")
    c2 = Client("c2")
    f1 = c1.recv_frame()
    f2 = c2.recv_frame()
    check("player1 receives START", f1.get("type") == "START" and f1.get("player") == 1, json.dumps(f1))
    check("player2 receives START", f2.get("type") == "START" and f2.get("player") == 2, json.dumps(f2))

    # --- 2) SCORE 转发 ---
    c1.send({"type": "SCORE", "score": 350})
    f = c2.recv_frame()
    check("rival receives SCORE 350", f.get("type") == "SCORE" and f.get("score") == 350, json.dumps(f))
    check("sender does NOT get its own SCORE echoed", c1.expect_silence(), "no frame within 0.6s")

    c2.send({"type": "SCORE", "score": 420})
    f = c1.recv_frame()
    check("reverse direction SCORE 420", f.get("type") == "SCORE" and f.get("score") == 420, json.dumps(f))

    # --- 3) 第三人 ROOM_FULL ---
    c3 = Client("c3")
    try:
        f3 = c3.recv_frame()
        ok = f3.get("type") == "ROOM_FULL"
        detail = json.dumps(f3)
    except (ConnectionError, TimeoutError) as e:
        ok, detail = False, repr(e)
    check("third client gets ROOM_FULL", ok, detail)
    # 服务端应随即关闭该连接
    try:
        rest = c3.sock.recv(64)
        closed = rest == b""
    except (socket.timeout, OSError):
        closed = False
    check("third connection closed by server", closed, "recv() == b''")
    c3.close()

    # --- 4) 双方 DEAD → GAMEOVER ---
    c1.send({"type": "DEAD", "score": 1200})
    check("first DEAD alone does not end the game", c2.expect_silence(), "no GAMEOVER yet")
    c2.send({"type": "DEAD", "score": 900})
    g1 = c1.recv_frame()
    g2 = c2.recv_frame()
    ok = (g1.get("type") == "GAMEOVER" and g1.get("scores") == [1200, 900] and g1.get("winner") == 1)
    check("player1 receives GAMEOVER", ok, json.dumps(g1))
    ok = (g2.get("type") == "GAMEOVER" and g2.get("scores") == [1200, 900] and g2.get("winner") == 1)
    check("player2 receives GAMEOVER", ok, json.dumps(g2))

    # --- 5) 同分 winner=0 ---
    c1.send({"type": "DEAD", "score": 500})
    c2.send({"type": "DEAD", "score": 500})
    t1 = c1.recv_frame()
    t2 = c2.recv_frame()
    ok = (t1.get("type") == "GAMEOVER" and t1.get("scores") == [500, 500] and t1.get("winner") == 0)
    check("tie -> winner=0", ok, json.dumps(t1))
    check("tie broadcast reaches both", t2.get("winner") == 0, json.dumps(t2))

    # --- 6) QUIT → 对端收到 OPPONENT_LEFT ---
    c1.send({"type": "QUIT"})
    try:
        f = c2.recv_frame()
        ok = f.get("type") == "OPPONENT_LEFT"
        detail = json.dumps(f)
    except (ConnectionError, TimeoutError) as e:
        ok, detail = False, repr(e)
    check("rival notified after QUIT", ok, detail)

    c1.close()
    c2.close()

    # --- 7) 断线后房间可重新配对 ---
    time.sleep(0.3)
    d1 = Client("d1")
    d2 = Client("d2")
    s1 = d1.recv_frame()
    s2 = d2.recv_frame()
    check("room reusable after disconnect (p1)", s1.get("player") == 1, json.dumps(s1))
    check("room reusable after disconnect (p2)", s2.get("player") == 2, json.dumps(s2))
    d1.close()
    d2.close()

    passed = sum(1 for _, ok, _ in results if ok)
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
