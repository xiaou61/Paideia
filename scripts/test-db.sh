#!/usr/bin/env bash
# 给一次测试运行分配一个独占的 MySQL 库，避免多个会话共用一个测试库时互相踩数据。
#
# 用法：
#   scripts/test-db.sh                                   # 在 backend/ 跑 mvn -B test
#   scripts/test-db.sh mvn -B -pl plugento-app -am test
#   scripts/test-db.sh --keep mvn -B test                # 跑完保留库（排查失败用）
#   scripts/test-db.sh --drop plugento_run_1018194500_65184
#
# 配置：被 .gitignore 忽略的 backend/config/test-db.local.env 里写（也可以直接导出同名环境变量）：
#   PLUGENTO_TEST_DB_URL=jdbc:mysql://127.0.0.1:3306/plugento_test?useSSL=false&allowPublicKeyRetrieval=true&connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true&characterEncoding=utf8
#   PLUGENTO_TEST_DB_USER=...
#   PLUGENTO_TEST_DB_PASSWORD=...
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
ENV_FILE="$ROOT/backend/config/test-db.local.env"

load_env() {
  local preset_url="${PLUGENTO_TEST_DB_URL:-}"
  if [[ -f "$ENV_FILE" ]]; then
    # shellcheck disable=SC1090
    source "$ENV_FILE"
    if [[ -n "$preset_url" ]]; then PLUGENTO_TEST_DB_URL="$preset_url"; fi
  fi
  if [[ -z "${PLUGENTO_TEST_DB_URL:-}" ]]; then
    echo "缺少 $ENV_FILE（或设置 PLUGENTO_TEST_DB_URL / PLUGENTO_TEST_DB_USER / PLUGENTO_TEST_DB_PASSWORD）" >&2
    exit 2
  fi
  export PLUGENTO_TEST_DB_URL
  export PLUGENTO_TEST_DB_USER="${PLUGENTO_TEST_DB_USER:-}"
  export PLUGENTO_TEST_DB_PASSWORD="${PLUGENTO_TEST_DB_PASSWORD:-}"
}

# 清理模式：DROP DATABASE <name>。用同一条 MySQL JDBC 驱动，不依赖本机有没有 mysql 客户端。
if [[ "${1:-}" == "--drop" ]]; then
  [[ -n "${2:-}" ]] || { echo "用法：$0 --drop <库名>" >&2; exit 2; }
  load_env
  driver="$(ls "$HOME/.m2/repository/com/mysql/mysql-connector-j"/*/mysql-connector-j-*.jar 2>/dev/null | tail -1 || true)"
  [[ -n "$driver" ]] || { echo "找不到 mysql-connector-j jar（先在 backend 跑一次 mvn 下载依赖）" >&2; exit 2; }
  tmp="$(mktemp -d)"
  trap 'rm -rf "$tmp"' EXIT
  cat >"$tmp/DropDb.java" <<'JAVA'
import java.sql.*;
public class DropDb {
    public static void main(String[] args) throws Exception {
        String url = System.getenv("PLUGENTO_TEST_DB_URL");
        String base = url.substring(0, url.indexOf('/', url.indexOf("//") + 2));
        try (Connection c = DriverManager.getConnection(base + "/information_schema",
                System.getenv("PLUGENTO_TEST_DB_USER"), System.getenv("PLUGENTO_TEST_DB_PASSWORD"));
             Statement s = c.createStatement()) {
            s.execute("DROP DATABASE IF EXISTS `" + args[0] + "`");
            System.out.println("已删除 " + args[0]);
        }
    }
}
JAVA
  java -cp "$(cygpath -w "$driver" 2>/dev/null || echo "$driver")" "$(cygpath -w "$tmp/DropDb.java" 2>/dev/null || echo "$tmp/DropDb.java")" "$2"
  exit 0
fi

KEEP=0
if [[ "${1:-}" == "--keep" ]]; then KEEP=1; shift; fi

load_env

RUN_DB=""
case "$PLUGENTO_TEST_DB_URL" in
  *//127.0.0.1|*//127.0.0.1[:/?]*|*//localhost|*//localhost[:/?]*)
    RUN_DB="plugento_run_$(date +%m%d%H%M%S)_$$"
    URL_NO_QUERY="${PLUGENTO_TEST_DB_URL%%\?*}"
    QUERY="${PLUGENTO_TEST_DB_URL#*\?}"
    [[ "$QUERY" == "$PLUGENTO_TEST_DB_URL" ]] && QUERY=""
    PREFIX="${URL_NO_QUERY%/*}"
    export PLUGENTO_TEST_DB_URL="${PREFIX}/${RUN_DB}?${QUERY:+$QUERY&}createDatabaseIfNotExist=true"
    echo "[test-db] 本次独占库：$RUN_DB"
    ;;
  *)
    REMOTE_DB="$(echo "$PLUGENTO_TEST_DB_URL" | sed -E 's#.*//[^/]+/([^?]+).*#\1#')"
    case "$REMOTE_DB" in
      *_test|*_e2e|*_test_*) ;;
      *)
        echo "[test-db] 拒绝在疑似非测试库上跑：$REMOTE_DB（库名需以 _test 或 _e2e 结尾）。" >&2
        exit 2
        ;;
    esac
    echo "[test-db] 远程测试库：不派生独占库，同一时刻只跑一轮。"
    ;;
esac

if [[ $# -eq 0 ]]; then
  cd "$ROOT/backend"
  set -- mvn -B test
elif [[ "${1:-}" == "mvn" ]]; then
  cd "$ROOT/backend"
fi

status=0
"$@" || status=$?

if [[ -n "$RUN_DB" ]]; then
  if [[ $status -eq 0 && $KEEP -eq 0 ]]; then
    "$0" --drop "$RUN_DB" || true
  else
    echo "[test-db] 库保留，排查用：$0 --drop $RUN_DB"
  fi
fi
exit $status
