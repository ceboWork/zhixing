#!/usr/bin/env bash
# 知行 · 一键打包运行（本机）
# 流程：构建前端 → 打包自包含 jar（内嵌前端）→ 启动（dev / H2 文件库）→ 自动打开默认浏览器进入登录页
# 用法：./run.sh 或 Finder 双击 run.command；Ctrl+C 或关闭终端窗口即停止服务
#       ./run.sh restart → 先停掉正在运行的服务，重新构建后以常驻后台方式启动（桌面快捷方式走这条）
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
SERVER_DIR="$ROOT/server"
WEB_DIR="$ROOT/web"
LOG_FILE="$SERVER_DIR/run.log"
JAR_FILE="$SERVER_DIR/target/zhixing-server.jar"
URL="http://localhost:8080/login"
HEALTH="http://localhost:8080/api/meta"

step() { printf '\n\033[1;32m==> %s\033[0m\n' "$1"; }

# --- 本机工具链：JDK 8 + Maven ---
export JAVA_HOME="/Library/Java/JavaVirtualMachines/jdk-1.8.jdk/Contents/Home"
JAVA="$JAVA_HOME/bin/java"
if [ ! -x "$JAVA" ]; then
  echo "未找到 JDK 8：$JAVA_HOME"
  exit 1
fi
if command -v mvn >/dev/null 2>&1; then
  MVN="mvn"
else
  MVN="/Users/cyh/Java/maven3.6.1/apache-maven-3.6.1/bin/mvn"
fi
# 从 Finder / .app 启动时不会加载 shell 配置，nvm 装的 node 要显式补进 PATH
NVM_BIN=""
for d in "$HOME"/.nvm/versions/node/*/bin; do
  if [ -x "$d/npm" ]; then NVM_BIN="$d"; fi
done
export PATH="$NVM_BIN:$PATH:/usr/local/bin:/opt/homebrew/bin"
command -v npm >/dev/null 2>&1 || { echo "未找到 npm/node，请确认已安装 Node.js"; exit 1; }

MAVEN_OFFLINE=(-o -Dmaven.legacyLocalRepo=true -Dmaven.repo.local=/Users/cyh/Java/maven3.6.1/repository)
MAVEN_ONLINE=(-Dmaven.legacyLocalRepo=true -Dmaven.repo.local=/Users/cyh/Java/maven3.6.1/repository)

# --- 运行模式：默认前台（终端双击）；restart 先停旧服务、构建后常驻后台 ---
MODE="fg"
if [ "${1:-}" = "restart" ]; then MODE="restart"; fi

# 只认「监听 8080 且命令行里带知行 jar」的进程，避免按名字误伤同名 shell
stop_running() {
  local pids p cmd
  pids="$(lsof -nP -iTCP:8080 -sTCP:LISTEN -t 2>/dev/null || true)"
  if [ -z "$pids" ]; then return 0; fi
  for p in $pids; do
    cmd="$(ps -o command= -p "$p" 2>/dev/null || true)"
    case "$cmd" in
      *zhixing-server.jar*)
        step "停止已运行的知行服务（pid $p）"
        kill "$p" 2>/dev/null || true
        ;;
      *)
        echo "8080 被其他程序占用（pid $p：$cmd），请先手动释放"
        exit 1
        ;;
    esac
  done
  for _ in $(seq 1 20); do
    if ! lsof -nP -iTCP:8080 -sTCP:LISTEN >/dev/null 2>&1; then echo "已停止"; return 0; fi
    sleep 1
  done
  echo "优雅停止超时，强制结束"
  for p in $pids; do kill -9 "$p" 2>/dev/null || true; done
  sleep 1
}

if [ "$MODE" = "restart" ]; then
  stop_running
  if lsof -nP -iTCP:8080 -sTCP:LISTEN >/dev/null 2>&1; then
    echo "停止旧服务后 8080 仍被占用，请手动检查：lsof -nP -iTCP:8080 -sTCP:LISTEN"
    exit 1
  fi
elif lsof -nP -iTCP:8080 -sTCP:LISTEN >/dev/null 2>&1; then
  if curl -sf -m 2 "$HEALTH" >/dev/null 2>&1; then
    step "知行服务已在运行，直接打开浏览器"
    open "$URL" 2>/dev/null || true
    exit 0
  fi
  echo "8080 端口被其他程序占用，请先释放端口后重试"
  exit 1
fi

step "1/3 构建前端 (web/dist)"
(cd "$WEB_DIR" && npm run build)

step "2/3 打包服务端 (jar 内嵌前端)"
if ! (cd "$SERVER_DIR" && "$MVN" "${MAVEN_OFFLINE[@]}" -q clean package -DskipTests); then
  echo "离线打包失败，改用在线仓库重试…"
  (cd "$SERVER_DIR" && "$MVN" "${MAVEN_ONLINE[@]}" -q clean package -DskipTests)
fi
[ -f "$JAR_FILE" ] || { echo "打包失败：未找到 $JAR_FILE"; exit 1; }

step "3/3 启动服务（日志：server/run.log）"
cd "$SERVER_DIR"

if [ "$MODE" = "restart" ]; then
  nohup "$JAVA" -jar "$JAR_FILE" > "$LOG_FILE" 2>&1 &
  BG_PID=$!
  READY=""
  for _ in $(seq 1 60); do
    if curl -sf -m 2 "$HEALTH" >/dev/null 2>&1; then READY=1; break; fi
    if ! kill -0 "$BG_PID" 2>/dev/null; then break; fi
    sleep 1
  done
  if [ -n "$READY" ]; then
    echo "服务已后台启动：pid $BG_PID，日志 $LOG_FILE"
    open "$URL" 2>/dev/null || xdg-open "$URL" 2>/dev/null || true
    exit 0
  fi
  echo "启动失败，最近日志如下："
  tail -n 30 "$LOG_FILE"
  exit 1
fi

"$JAVA" -jar "$JAR_FILE" > "$LOG_FILE" 2>&1 &
JAVA_PID=$!
TAIL_PID=""
trap 'kill "$JAVA_PID" 2>/dev/null || true' EXIT INT TERM

for i in $(seq 1 60); do
  if curl -sf -m 2 "$HEALTH" >/dev/null 2>&1; then
    echo "服务已就绪，正在打开浏览器：$URL"
    open "$URL" 2>/dev/null || xdg-open "$URL" 2>/dev/null || echo "请手动打开 $URL"
    break
  fi
  if ! kill -0 "$JAVA_PID" 2>/dev/null; then
    echo "服务启动失败，最近日志如下："
    tail -n 30 "$LOG_FILE"
    exit 1
  fi
  if [ "$i" = "1" ]; then
    tail -n 200 -f "$LOG_FILE" &
    TAIL_PID=$!
  fi
  sleep 1
done

wait "$JAVA_PID" || true
[ -n "$TAIL_PID" ] && kill "$TAIL_PID" 2>/dev/null || true
