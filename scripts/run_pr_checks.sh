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
  ":tools:puzzle-pack:test"
  # The backend: its shared core on the JVM and on Node (schema, migration verification, services, ApiRouter),
  # the Ktor host's tests run twice (Ktor routes, then ApiRouter: `routerTest`), and the Cloudflare host's own.
  ":server:core:check"
  ":server:check"
  ":server:workers:check"
  # Every shell compiles its own Metro graph, so each one is a separate check.
  ":apps:android-app:assembleDebug"
  ":apps:desktop-app:compileKotlin"
  ":apps:web-app:compileKotlinWasmJs"
  # The chess rules also run on wasm (Node, no browser needed): the web app depends on them.
  ":libs:chess:wasmJsNodeTest"
  # …and on Kotlin/JS, which the Cloudflare host (server/workers) runs them on.
  ":libs:chess:jsNodeTest"
)

if [[ "$(uname -s)" == "Darwin" ]]; then
  TASKS+=(
    "iosSimulatorArm64Test"
    ":apps:ios-app:linkDebugFrameworkIosSimulatorArm64"
  )
else
  # Linking needs Xcode, but the iOS sources and the iOS Metro graph compile anywhere.
  TASKS+=(":apps:ios-app:compileKotlinIosSimulatorArm64")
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

# Compose resources are not Android resources: `\'` is shown literally, so write a plain apostrophe.
echo "▶ no escaped apostrophes in composeResources"
if grep -rnF "\\'" --include='*.xml' $(find . -path ./build -prune -o -type d -name composeResources -print); then
  echo "❌ escaped apostrophes"
  FAILURES+=("escaped apostrophes in composeResources")
else
  echo "✅ no escaped apostrophes"
fi
echo

# Spanish is the default (`values`); English (`values-en`) and Catalan (`values-ca`) must have exactly the same
# strings, or that language silently shows Spanish for the missing ones. The app follows the device's language.
echo "▶ every string in Spanish, English and Catalan"
UNTRANSLATED=()
while IFS= read -r dir; do
  keys() { grep -o '<\(string\|plurals\) name="[^"]*"' "$1" 2>/dev/null | sort; }
  base="$(keys "${dir}/values/strings.xml")"
  for locale in en ca; do
    if [ "$(keys "${dir}/values-${locale}/strings.xml")" != "${base}" ]; then
      UNTRANSLATED+=("${dir}/values-${locale}")
    fi
  done
done < <(find features libs -type d -path '*/src/commonMain/composeResources' -not -path '*/build/*')
if [ ${#UNTRANSLATED[@]} -eq 0 ]; then
  echo "✅ every string translated"
else
  printf '❌ keys differ from values/: %s\n' "${UNTRANSLATED[@]}"
  FAILURES+=("untranslated strings")
fi
echo

# Every module with Compose resources must ship them in the APK, or the app crashes on its first string
# ("Missing resource with path: composeResources/…"). See `androidResources` in KmpLibraryPlugin.
echo "▶ composeResources packaged in the Android APK"
APK="apps/android-app/build/outputs/apk/debug/android-app-debug.apk"
if [ -f "${APK}" ]; then
  PACKAGED="$(unzip -Z1 "${APK}" | grep -o '^assets/composeResources/[^/]*' | sort -u)"
  MISSING=()
  while IFS= read -r dir; do
    module="${dir%/src/commonMain/composeResources}"
    # The package is the module path: features/play/presentation -> com.goda87.ajedrez.play.presentation.
    package="com.goda87.ajedrez.$(echo "${module#./}" | sed -E 's#^(features|libs)/##; s#/#.#g').resources"
    grep -qx "assets/composeResources/${package}" <<<"${PACKAGED}" || MISSING+=("${package}")
  done < <(find ./features ./libs -type d -path '*/src/commonMain/composeResources')
  if [ "${#MISSING[@]}" -eq 0 ]; then
    echo "✅ composeResources packaged"
  else
    printf -- '❌ missing from the APK: %s\n' "${MISSING[@]}"
    FAILURES+=("composeResources missing from the APK")
  fi
else
  echo "❌ ${APK} not built"
  FAILURES+=("composeResources packaged (no APK)")
fi
echo

if [ "${#FAILURES[@]}" -eq 0 ]; then
  echo "All checks passed ✅"
  exit 0
fi

echo "Failed checks ❌"
printf -- '- %s\n' "${FAILURES[@]}"
exit 1
