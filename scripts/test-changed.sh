#!/usr/bin/env bash
# 只跑「自某个基线以来后端改动过的 Maven 模块」的单测（内环用，别跑全量）。
#
# 用法：
#   scripts/test-changed.sh                 # 基线 origin/master（含未提交改动）
#   scripts/test-changed.sh <ref>           # 指定基线，如 HEAD~3、f8086f32
#   scripts/test-changed.sh --list [ref]    # 只列出改动模块，不跑
#   scripts/test-changed.sh --dry-run [ref] # 只打印将执行的命令，不跑
#
# 逻辑：git diff 出 backend/ 下改动文件 → 归到模块目录（路径第一段）→ 只保留真含 pom.xml 的模块；
# 若根 pom（backend/pom.xml）变了，视为全模块受影响。再先 `install -DskipTests` 备好依赖，
# 然后只在改动模块上跑测试（不带 -am，避免把依赖模块的测试也重跑）。
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

MODE="run"
if [[ "${1:-}" == "--list" ]]; then MODE="list"; shift; fi
if [[ "${1:-}" == "--dry-run" ]]; then MODE="dryrun"; shift; fi
BASE="${1:-origin/master}"

if ! git rev-parse --verify --quiet "$BASE" >/dev/null; then
  echo "[test-changed] 基线 '$BASE' 不存在（先 git fetch？）" >&2
  exit 2
fi

ALL_MODULES=()
while IFS= read -r line; do
  m="${line#<module>}"; m="${m%</module>}"
  ALL_MODULES+=("$m")
done < <(awk '/<modules>/,/<\/modules>/' backend/pom.xml | grep -oE '<module>[^<]+</module>')

mapfile -t FILES < <(git diff --name-only "$BASE" -- backend 2>/dev/null || true)

ROOTPOM_CHANGED=false
MODULES=()
for f in "${FILES[@]}"; do
  [[ "$f" == "backend/pom.xml" ]] && ROOTPOM_CHANGED=true
done

if $ROOTPOM_CHANGED; then
  MODULES=("${ALL_MODULES[@]}")
else
  while IFS= read -r m; do
    [[ -z "$m" ]] && continue
    [[ -f "backend/$m/pom.xml" ]] && MODULES+=("$m")
  done < <(printf '%s\n' "${FILES[@]:-}" | awk -F/ '$1=="backend" && NF>2 {print $2}' | sort -u)
fi

if [[ ${#MODULES[@]} -eq 0 ]]; then
  echo "[test-changed] 后端相对 $BASE 无模块改动，跳过。"
  exit 0
fi

CSV="$(IFS=,; echo "${MODULES[*]}")"
echo "[test-changed] 基线=$BASE 改动模块: $CSV"

if [[ "$MODE" == "list" ]]; then
  printf '%s\n' "${MODULES[@]}"
  exit 0
fi

cd "$ROOT/backend"
INSTALL_CMD=(mvn -B -q -T 1C -pl "$CSV" -am install -DskipTests)
TEST_CMD=(../scripts/test-db.sh mvn -B -T 1C -pl "$CSV" test)

if [[ "$MODE" == "dryrun" ]]; then
  echo "  1) ${INSTALL_CMD[*]}"
  echo "  2) ${TEST_CMD[*]}"
  exit 0
fi

echo "[test-changed] 先备依赖（install -DskipTests）…"
"${INSTALL_CMD[@]}"
echo "[test-changed] 跑改动模块的单测…"
"${TEST_CMD[@]}"
