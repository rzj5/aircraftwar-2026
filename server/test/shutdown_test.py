#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
实验五 · 服务端优雅退出自测（真实 Ctrl+C 语义）。

在 Windows 上用 Win32 API 精确模拟控制台 Ctrl+C：
  1) 以 CREATE_NEW_CONSOLE 启动服务端（独立控制台，就是用户双击运行的那样子）
  2) FreeConsole() 让本脚本脱离自己的控制台
  3) AttachConsole(server_pid) 挂到服务端的控制台
  4) GenerateConsoleCtrlEvent(CTRL_C_EVENT, 0) —— 等价于在窗口里按 Ctrl+C
  5) 检查进程退出码、shutdown hook 日志、两个端口是否真的释放

Linux / macOS 走 SIGINT。

输出全 ASCII（Windows 控制台 cp1252 会炸中文）。
"""
import ctypes
import ctypes.wintypes as wt
import os
import signal
import socket
import subprocess
import sys
import time

HERE = os.path.dirname(os.path.abspath(__file__))
SERVER_DIR = os.path.abspath(os.path.join(HERE, ".."))
JAVA = os.environ.get("JAVA") or (
    r"C:\jdk\jdk-17.0.2\bin\java.exe" if os.name == "nt" else "java")
LOG = os.path.join(SERVER_DIR, "server_shutdown_test.log")
RANKS = os.path.join(SERVER_DIR, "ranks_shutdown_test.txt")

CTRL_C_EVENT = 0
CTRL_BREAK_EVENT = 1

results = []


def check(name, ok, detail=""):
    results.append(ok)
    print(("[PASS] " if ok else "[FAIL] ") + name + (("  -> " + detail) if detail else ""))


def port_open(port):
    s = socket.socket()
    s.settimeout(0.5)
    try:
        s.connect(("127.0.0.1", port))
        return True
    except OSError:
        return False
    finally:
        s.close()


def port_bindable(port):
    s = socket.socket()
    try:
        s.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
        s.bind(("0.0.0.0", port))
        return True, ""
    except OSError as e:
        return False, repr(e)
    finally:
        s.close()


def send_ctrl_c_windows(pid):
    """挂到目标控制台并发 Ctrl+C。返回 (ok, detail)。"""
    k32 = ctypes.WinDLL("kernel32", use_last_error=True)
    k32.FreeConsole.restype = wt.BOOL
    k32.AttachConsole.argtypes = [wt.DWORD]
    k32.AttachConsole.restype = wt.BOOL
    k32.GenerateConsoleCtrlEvent.argtypes = [wt.DWORD, wt.DWORD]
    k32.GenerateConsoleCtrlEvent.restype = wt.BOOL
    k32.SetConsoleCtrlHandler.argtypes = [ctypes.c_void_p, wt.BOOL]
    k32.SetConsoleCtrlHandler.restype = wt.BOOL

    # 忽略本进程自己收到的 Ctrl+C，免得脚本跟着被杀
    k32.SetConsoleCtrlHandler(None, True)

    k32.FreeConsole()
    if not k32.AttachConsole(pid):
        return False, "AttachConsole failed: %d" % ctypes.get_last_error()
    time.sleep(0.2)
    if not k32.GenerateConsoleCtrlEvent(CTRL_C_EVENT, 0):
        err = ctypes.get_last_error()
        k32.FreeConsole()
        return False, "GenerateConsoleCtrlEvent failed: %d" % err
    time.sleep(0.2)
    k32.FreeConsole()
    return True, "CTRL_C_EVENT delivered"


def main():
    for p in (8888, 8080):
        if port_open(p):
            print("[ERROR] port %d already in use, stop the running server first" % p)
            return 2

    if os.path.exists(RANKS):
        os.remove(RANKS)
    if os.path.exists(LOG):
        os.remove(LOG)

    env = dict(os.environ)
    env.pop("JAVA_TOOL_OPTIONS", None)

    creationflags = 0
    if os.name == "nt":
        # 独立控制台 + 新进程组，等价于用户开一个 cmd 窗口跑 java
        creationflags = subprocess.CREATE_NEW_CONSOLE | subprocess.CREATE_NEW_PROCESS_GROUP

    with open(LOG, "w", encoding="utf-8") as logf:
        proc = subprocess.Popen(
            [JAVA, "-Dfile.encoding=UTF-8", "-cp", "out", "ServerMain", "--ranks-file", RANKS],
            cwd=SERVER_DIR, stdout=logf, stderr=subprocess.STDOUT, env=env,
            creationflags=creationflags)

        time.sleep(3.0)
        check("server started: 8888 listening", port_open(8888))
        check("server started: 8080 listening", port_open(8080))
        check("process alive before Ctrl+C", proc.poll() is None)

        if os.name == "nt":
            ok, detail = send_ctrl_c_windows(proc.pid)
            check("Ctrl+C delivered to server console", ok, detail)
        else:
            proc.send_signal(signal.SIGINT)
            check("SIGINT delivered to server", True, "SIGINT")

        try:
            code = proc.wait(timeout=15)
            exited = True
        except subprocess.TimeoutExpired:
            proc.kill()
            proc.wait(timeout=5)
            code, exited = None, False

    check("process exits after Ctrl+C", exited, "exit code=%s" % code)
    time.sleep(0.5)

    with open(LOG, "r", encoding="utf-8", errors="replace") as f:
        text = f.read()
    check("shutdown hook ran",
          "收到退出信号" in text and "两个端口已释放" in text,
          " | ".join(l.strip() for l in text.splitlines() if "退出信号" in l or "端口已释放" in l))

    for p in (8888, 8080):
        ok, detail = port_bindable(p)
        check("port %d released (rebindable)" % p, ok, detail)

    passed = sum(1 for x in results if x)
    print("---")
    print("RESULT: %d/%d checks passed" % (passed, len(results)))
    print("server log: " + LOG)
    return 0 if passed == len(results) else 1


if __name__ == "__main__":
    sys.exit(main())
