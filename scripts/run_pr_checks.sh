#!/usr/bin/env bash
# Everything CI checks, runnable locally. Exits non-zero if any step fails, after running all of them.
set -u

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "${ROOT_DIR}" || exit 1

TASKS=(
  "spotlessCheck"
  "detekt"
  # Unit tests of every KMP module on the JVM target — the fast, host-independent signal.
  "jvmTest"
  # JVM-only tools (no KMP targets, so `jvmTest` skips them).
  ":tools:bot-arena:test"
  # Every shell compiles its own Metro graph, so each one is a separate check.
  ":apps:android-app:assembleDebug"
  ":apps:desktop-app:compileKotlin"
  ":apps:web-app:compileKotlinWasmJs"
  # The chess rules also run on wasm (Node, no browser needed): the web app depends on them.
  ":libs:chess:wasmJsNodeTest"
)

if [[ "$(uname -s)" == "Darwin" ]]; then
  TASKS+=(
    "iosSimulatorArm64Test"
    ":apps:ios-app:linkDebugFrameworkIosSimulatorArm64"
  )
fi

FAILURES=()
for task in "${TASKS[@]}"; do
  echo "▶ ./gradlew ${task}"
  if ./gradlew "${task}"; then
    echo "✅ ${task}"
  else
    echo "❌ ${task}"
    FAILURES+=("${task}")
  fi
  echo
done

if [ "${#FAILURES[@]}" -eq 0 ]; then
  echo "All checks passed ✅"
  exit 0
fi

echo "Failed checks ❌"
printf -- '- %s\n' "${FAILURES[@]}"
exit 1
