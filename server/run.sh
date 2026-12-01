#!/usr/bin/env bash
# 实验五 · 服务端启动脚本
#   bash run.sh                      前台运行（Ctrl+C 干净退出）
#   bash run.sh --ranks-file x.txt   指定排行榜数据文件
# 端口：TCP 8888 联机对战 / HTTP 8080 云排行榜
set -euo pipefail

cd "$(dirname "$0")"

if [ -n "${JAVA_HOME:-}" ] && [ -x "${JAVA_HOME}/bin/java" ]; then
  JAVA="${JAVA_HOME}/bin/java"
elif command -v java >/dev/null 2>&1; then
  JAVA="java"
elif [ -x "/c/jdk/jdk-17.0.2/bin/java.exe" ]; then
  JAVA="/c/jdk/jdk-17.0.2/bin/java.exe"
else
  echo "[run] 找不到 java，请设置 JAVA_HOME 或把 JDK 加入 PATH" >&2
  exit 1
fi

if [ ! -d out ] || [ -z "$(ls -A out 2>/dev/null)" ]; then
  echo "[run] out/ 为空，先编译：bash build.sh" >&2
  exit 1
fi

# 日志同时写一份到 server/server.log（.gitignore 已忽略 *.log）
# 注意：这里不要用 exec —— 管道会让 exec 只替换子 shell，Ctrl+C 反而更难转发。
# 直接跑在管道里，Ctrl+C 会发给整个前台进程组，java 能收到 SIGINT 走 shutdown hook。
"$JAVA" -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8 \
  -cp out ServerMain "$@" 2>&1 | tee -a server.log
