#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
实验五 · 服务端健壮性自测：脏报文 / 异常断线不能打死主循环。

覆盖：
  1) 空行、非 JSON、缺 type、未知 type → 服务端不崩、不回错误帧
  2) 收到 SCORE 后立刻 RST 断开（SO_LINGER=0）→ 对端收到 OPPONENT_LEFT，房间可复用
  3) 一个客户端半途消失后，新客户端仍能正常配对（accept 循环没死）
  4) 单方连入后一直不连第二人 → 服务端不超时踢人（PPT 未要求超时）
输出全 ASCII。
"""
import json
import socket
import struct
import sys
import time

HOST = sys.argv[1] if len(sys.argv) > 1 else "127.0.0.1"
PORT = int(sys.argv[2]) if len(sys.argv) > 2 else 8888

results = []


def check(name, ok, detail=""):
    results.append(ok)
    print(("[PASS] " if ok else "[FAIL] ") + name + (("  -> " + detail) if detail else ""))


class C:
    def __init__(self):
        self.s = socket.create_connection((HOST, PORT), timeout=5)
        self.s.settimeout(5)
        self.buf = b""

    def send_raw(self, data):
        self.s.sendall(data)

    def recv_frame(self, timeout=5):
        deadline = time.time() + timeout
        while b"\n" not in self.buf:
            self.s.settimeout(max(0.1, deadline - time.time()))
            chunk = self.s.recv(4096)
            if not chunk:
                raise ConnectionError("closed")
            self.buf += chunk
        line, self.buf = self.buf.split(b"\n", 1)
        return json.loads(line.decode("utf-8"))

    def silence(self, seconds=0.6):
        self.s.settimeout(seconds)
        try:
            chunk = self.s.recv(4096)
        except socket.timeout:
            return True
        if not chunk:
            return False
        self.buf += chunk
        return b"\n" not in self.buf

    def rst(self):
        """硬断：发 RST 而不是 FIN，模拟手机断网 / 进程被杀。"""
        self.s.setsockopt(socket.SOL_SOCKET, socket.SO_LINGER, struct.pack("ii", 1, 0))
        self.s.close()

    def close(self):
        try:
            self.s.close()
        except OSError:
            pass


def main():
    print("=== robustness self-test against %s:%d ===" % (HOST, PORT))

    a = C()
    b = C()
    check("pair gets START", a.recv_frame().get("type") == "START" and b.recv_frame().get("type") == "START")

    # --- 1) 脏报文 ---
    a.send_raw(b"\n")                                  # 空行
    a.send_raw(b"this is not json\n")                  # 非 JSON
    a.send_raw(b'{"score":1}\n')                       # 缺 type
    a.send_raw(b'{"type":"MOVE","score":1}\n')         # 未知 type
    a.send_raw(b'{"type":"SCORE"}\n')                  # SCORE 缺 score
    a.send_raw(b'{"type":"SCORE","score":"abc"}\n')    # score 不是数字
    a.send_raw(b'{"type":"SCORE","score":77}\n')       # 正常帧，验证连接还活着
    try:
        f = b.recv_frame()
        ok = f.get("type") == "SCORE" and f.get("score") == 77
        detail = json.dumps(f)
    except Exception as e:  # noqa: BLE001
        ok, detail = False, repr(e)
    check("garbage frames tolerated, connection still works", ok, detail)
    check("garbage frames produce no error reply", a.silence(), "no frame to sender")

    # --- 2) RST 断开 ---
    a.rst()
    try:
        f = b.recv_frame()
        ok = f.get("type") == "OPPONENT_LEFT"
        detail = json.dumps(f)
    except Exception as e:  # noqa: BLE001
        ok, detail = False, repr(e)
    check("rival told OPPONENT_LEFT after RST", ok, detail)
    b.close()

    # --- 3) 主循环没死，房间可复用 ---
    time.sleep(0.4)
    c = C()
    d = C()
    try:
        s1 = c.recv_frame()
        s2 = d.recv_frame()
        ok = s1.get("player") == 1 and s2.get("player") == 2
        detail = json.dumps(s1) + " / " + json.dumps(s2)
    except Exception as e:  # noqa: BLE001
        ok, detail = False, repr(e)
    check("accept loop survived, room reusable", ok, detail)

    # --- 4) 单人不超时 ---
    c.close()
    d.close()
    time.sleep(0.4)
    e = C()
    check("single client not kicked (no timeout)", e.silence(1.5), "no ROOM_FULL / no close")
    e.close()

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
