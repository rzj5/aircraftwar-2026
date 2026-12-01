#!/usr/bin/env bash
# 实验五 · 服务端一键全量自测
#   bash test/run_all.sh
#
# 顺序刻意安排成：空榜 → curl（PPT 要求的两条）→ 对战 → 健壮性 → 并发 → HTTP 接口
# → 重启恢复 → Ctrl+C 退出。curl 放最前面，是为了让 "GET 返回含 test 的数组"
# 不被后面的压测数据挤出前 20 名。
#
# 输出同时写 test/evidence/*.txt，便于贴进报告。
set -uo pipefail

cd "$(dirname "$0")/.."
SERVER_DIR="$(pwd)"
EVID="$SERVER_DIR/test/evidence"
mkdir -p "$EVID"

JAVA="/c/jdk/jdk-17.0.2/bin/java.exe"
[ -x "$JAVA" ] || JAVA="java"

PASS=0
FAIL=0
step() { printf '\n===== %s =====\n' "$1"; }
verdict() {
  if [ "$1" -eq 0 ]; then PASS=$((PASS+1)); echo "==> OK: $2";
  else FAIL=$((FAIL+1)); echo "==> FAILED: $2"; fi
}

# ---------- 0. 确保端口干净 ----------
step "0. 清理端口"
for p in 8888 8080; do
  PID=$(netstat -ano 2>/dev/null | grep LISTENING | grep ":$p " | head -1 | awk '{print $NF}')
  if [ -n "${PID:-}" ]; then
    echo "端口 $p 被 PID $PID 占用，先结束它"
    powershell -NoProfile -Command "Stop-Process -Id $PID -Force" 2>/dev/null
    sleep 1
  fi
done
echo "端口已清理"

# ---------- 1. 编译 ----------
step "1. 编译"
bash build.sh 2>&1 | tee "$EVID/01-build.txt"
verdict "${PIPESTATUS[0]}" "编译"

# ---------- 2. 启动（空榜） ----------
step "2. 启动服务端（空榜）"
rm -f ranks.txt
"$JAVA" -Dfile.encoding=UTF-8 -cp out ServerMain > "$EVID/02-server.log" 2>&1 &
SERVER_PID=$!
sleep 3
head -20 "$EVID/02-server.log"
netstat -ano | grep LISTENING | grep -E ":8888 |:8080 " | tee "$EVID/02-ports.txt"
grep -q ":8888 " "$EVID/02-ports.txt" && grep -q ":8080 " "$EVID/02-ports.txt"
verdict $? "8888 与 8080 均在监听"

# ---------- 3. curl（PPT 要求的两条，空榜上跑） ----------
step "3. curl 验证（PPT 要求）"
{
  echo '$ curl -X POST http://127.0.0.1:8080/api/ranks -d '"'"'{"name":"test","score":100}'"'"''
  curl -s -w "\n[HTTP %{http_code}]\n" -X POST http://127.0.0.1:8080/api/ranks -d '{"name":"test","score":100}'
  echo
  echo '$ curl http://127.0.0.1:8080/api/ranks'
  curl -s -w "\n[HTTP %{http_code}]\n" http://127.0.0.1:8080/api/ranks
} 2>&1 | tee "$EVID/03-curl.txt"
grep -q "HTTP 200" "$EVID/03-curl.txt" && grep -q '"name":"test"' "$EVID/03-curl.txt"
verdict $? "curl POST/GET 返回 200 且数组含 test"

# ---------- 4. TCP 对战 ----------
step "4. TCP 8888 联机对战全流程"
PYTHONIOENCODING=utf-8 python test/tcp_battle_test.py 2>&1 | tee "$EVID/04-tcp.txt"
verdict "${PIPESTATUS[0]}" "TCP 对战 15 项断言"

# ---------- 5. 健壮性 ----------
step "5. 脏报文 / 异常断线健壮性"
PYTHONIOENCODING=utf-8 python test/robustness_test.py 2>&1 | tee "$EVID/05-robustness.txt"
verdict "${PIPESTATUS[0]}" "健壮性 6 项断言"

# ---------- 6. 并发压力 ----------
step "6. 并发压力（1000 次并发 POST + TCP 10 轮 x 50 帧）"
PYTHONIOENCODING=utf-8 python test/concurrency_test.py 2>&1 | tee "$EVID/06-concurrency.txt"
verdict "${PIPESTATUS[0]}" "并发 4 项断言"

# ---------- 7. HTTP 排行榜 ----------
step "7. HTTP 8080 云排行榜"
PYTHONIOENCODING=utf-8 python test/http_rank_test.py 2>&1 | tee "$EVID/07-http.txt"
verdict "${PIPESTATUS[0]}" "HTTP 排行榜 15 项断言"

# ---------- 8. 重启恢复 ----------
step "8. 重启后榜单恢复（落盘验证）"
BEFORE_COUNT=$(curl -s http://127.0.0.1:8080/api/ranks | python -c "import sys,json;print(len(json.load(sys.stdin)))" 2>/dev/null || echo 0)
echo "重启前前 20 条的数量: $BEFORE_COUNT"
powershell -NoProfile -Command "Stop-Process -Id $SERVER_PID -Force" 2>/dev/null
sleep 1.5
echo "--- ranks.txt（前 5 行，共 $(wc -l < ranks.txt) 行）---"
head -5 ranks.txt | tee "$EVID/08-ranks.txt"
"$JAVA" -Dfile.encoding=UTF-8 -cp out ServerMain > "$EVID/08-server-restart.log" 2>&1 &
SERVER_PID=$!
sleep 3
grep "载入" "$EVID/08-server-restart.log" | tee -a "$EVID/08-ranks.txt"
AFTER=$(curl -s http://127.0.0.1:8080/api/ranks)
AFTER_COUNT=$(echo "$AFTER" | python -c "import sys,json;print(len(json.load(sys.stdin)))" 2>/dev/null || echo 0)
echo "重启后前 20 条的数量: $AFTER_COUNT"
grep -q "载入" "$EVID/08-server-restart.log" && [ "$AFTER_COUNT" -gt 0 ] && [ "$AFTER_COUNT" = "$BEFORE_COUNT" ]
verdict $? "重启后从 ranks.txt 恢复榜单（条数一致）"

# ---------- 9. Ctrl+C 优雅退出 ----------
step "9. 停掉当前服务端，跑 Ctrl+C 专项测试"
powershell -NoProfile -Command "Stop-Process -Id $SERVER_PID -Force" 2>/dev/null
sleep 1.5
PYTHONIOENCODING=utf-8 python test/shutdown_test.py 2>&1 | tee "$EVID/09-shutdown.txt"
verdict "${PIPESTATUS[0]}" "Ctrl+C 优雅退出 + 端口释放"

# ---------- 汇总 ----------
step "汇总"
echo "通过 $PASS 组，失败 $FAIL 组"
echo "证据目录：$EVID"
[ "$FAIL" -eq 0 ] || exit 1
