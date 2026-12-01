#!/usr/bin/env bash
# 实验五 · 服务端编译脚本
#   bash build.sh          编译到 out/
#   bash build.sh clean    先清理再编译
# 依赖：JDK 8+（本机 /c/jdk/jdk-17.0.2）。可用 JAVA_HOME 覆盖。
set -euo pipefail

cd "$(dirname "$0")"

# --- 找 JDK：优先 JAVA_HOME，其次 PATH，最后本机默认安装路径 ---
if [ -n "${JAVA_HOME:-}" ] && [ -x "${JAVA_HOME}/bin/javac" ]; then
  JAVAC="${JAVA_HOME}/bin/javac"
elif command -v javac >/dev/null 2>&1; then
  JAVAC="javac"
elif [ -x "/c/jdk/jdk-17.0.2/bin/javac.exe" ]; then
  JAVAC="/c/jdk/jdk-17.0.2/bin/javac.exe"
else
  echo "[build] 找不到 javac，请设置 JAVA_HOME 或把 JDK 加入 PATH" >&2
  exit 1
fi

if [ "${1:-}" = "clean" ]; then
  rm -rf out
  echo "[build] 已清理 out/"
fi

mkdir -p out

# 源文件清单（避免 Windows 下 find 的 CRLF 问题，用数组收集）
SOURCES=()
while IFS= read -r f; do
  SOURCES+=("$f")
done < <(find src -name "*.java" | sort)

if [ ${#SOURCES[@]} -eq 0 ]; then
  echo "[build] src 下没有 .java 文件" >&2
  exit 1
fi

echo "[build] javac: $JAVAC"
echo "[build] 源文件 ${#SOURCES[@]} 个："
printf '        %s\n' "${SOURCES[@]}"

"$JAVAC" -encoding UTF-8 -d out "${SOURCES[@]}"

echo "[build] 编译成功 → out/"
ls -1 out/*.class | sed 's/^/        /'
