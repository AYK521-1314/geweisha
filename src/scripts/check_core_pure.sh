#!/usr/bin/env bash
# 守护约束：core 模块为纯 Java，字节码中不得出现任何 libGDX 引用。用法：./scripts/check_core_pure.sh
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
OUT="$ROOT/core/build/classes/java/main"
[ -d "$OUT" ] || { echo "core 尚未编译，请先 ./gradlew :core:classes"; exit 1; }
if grep -rl "com/badlogicgames" "$OUT" >/dev/null 2>&1; then
  echo "FAIL: core 字节码引用了 libGDX:"; grep -rl "com/badlogicgames" "$OUT"; exit 1
fi
echo "PASS: core ($(find "$OUT" -name '*.class' | wc -l) 个 class) 无 libGDX 引用"
