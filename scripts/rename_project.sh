#!/usr/bin/env bash
# Turns this template into a new project: base package, source directories, application id and app name on
# every platform.
#
#   ./scripts/rename_project.sh <base.package> "<App Name>" [application.id]
#   ./scripts/rename_project.sh com.acme.notes "Acme Notes"
#   ./scripts/rename_project.sh com.acme.notes "Acme Notes" com.acme.notes.app
#
# Run it once, on a clean working tree, then `./gradlew clean` and re-sync the IDE.
set -euo pipefail

usage() {
  sed -n '2,8p' "$0" | sed 's/^# \{0,1\}//'
  exit 1
}

[ $# -ge 2 ] || usage

NEW_PKG="$1"
NEW_NAME="$2"
NEW_APP_ID="${3:-$1}"
PKG_REGEX='^[a-z][a-z0-9_]*(\.[a-z][a-z0-9_]*)+$'

[[ "$NEW_PKG" =~ $PKG_REGEX ]] || { echo "Invalid package name: $NEW_PKG" >&2; exit 1; }
[[ "$NEW_APP_ID" =~ $PKG_REGEX ]] || { echo "Invalid application id: $NEW_APP_ID" >&2; exit 1; }

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

OLD_PKG="$(grep '^APP_PACKAGE=' gradle.properties | cut -d= -f2)"
OLD_PATH="${OLD_PKG//.//}"
NEW_PATH="${NEW_PKG//.//}"
PROJECT_NAME="$(printf '%s' "$NEW_NAME" | tr -cd '[:alnum:]')"
[ -n "$PROJECT_NAME" ] || { echo "The app name needs at least one letter or digit." >&2; exit 1; }

if [ "$OLD_PKG" = "$NEW_PKG" ]; then
  echo "The project already uses $NEW_PKG." >&2
  exit 1
fi

export OLD_PKG NEW_PKG OLD_PATH NEW_PATH NEW_NAME NEW_APP_ID PROJECT_NAME

echo "Package:        $OLD_PKG → $NEW_PKG"
echo "Application id: $NEW_APP_ID"
echo "App name:       $NEW_NAME ($PROJECT_NAME)"

# 1. Package and path references in every text file of the project.
find . -type f \
  \( -name '*.kt' -o -name '*.kts' -o -name '*.xml' -o -name '*.md' -o -name '*.properties' -o -name '*.pro' \
     -o -name '*.swift' -o -name '*.xcconfig' -o -name '*.pbxproj' -o -name '*.html' -o -name '*.toml' \
     -o -name '*.yml' \) \
  -not -path './.git/*' -not -path '*/build/*' -not -path './.gradle/*' -not -path '*/.kotlin/*' \
  -not -path './scripts/rename_project.sh' -print0 |
  xargs -0 perl -pi -e 's/\Q$ENV{OLD_PKG}\E/$ENV{NEW_PKG}/g; s{\Q$ENV{OLD_PATH}\E}{$ENV{NEW_PATH}}g'

# 2. App identity.
perl -pi -e 's/^APP_NAME=.*/APP_NAME=$ENV{NEW_NAME}/; s/^APP_ID=.*/APP_ID=$ENV{NEW_APP_ID}/' gradle.properties
perl -pi -e 's/^APP_NAME=.*/APP_NAME=$ENV{NEW_NAME}/; s/^BUNDLE_ID=.*/BUNDLE_ID=$ENV{NEW_APP_ID}/' \
  apps/ios-app/iosApp/Configuration/Config.xcconfig
perl -pi -e 's/PRODUCT_NAME = [^;]+;/PRODUCT_NAME = $ENV{PROJECT_NAME};/; s/\b\w+\.app\b/$ENV{PROJECT_NAME}.app/g' \
  apps/ios-app/iosApp/iosApp.xcodeproj/project.pbxproj
perl -pi -e 's{<title>.*</title>}{<title>$ENV{NEW_NAME}</title>}' apps/web-app/src/wasmJsMain/resources/index.html
perl -pi -e 's/^rootProject\.name = .*/rootProject.name = "$ENV{PROJECT_NAME}"/' settings.gradle.kts

# 3. Source directories: */kotlin/<old/path> → */kotlin/<new/path>.
mapfile -t SOURCE_DIRS < <(find . -type d -path "*/kotlin/$OLD_PATH" -not -path '*/build/*' -not -path './.git/*')
for dir in "${SOURCE_DIRS[@]}"; do
  base="${dir%/"$OLD_PATH"}"
  tmp="$base/.rename_tmp"
  mv "$dir" "$tmp"
  # Remove the now-empty parents of the old path (com/example), never the source root itself.
  parent="$(dirname "$base/$OLD_PATH")"
  while [ "$parent" != "$base" ] && rmdir "$parent" 2>/dev/null; do parent="$(dirname "$parent")"; done
  mkdir -p "$(dirname "$base/$NEW_PATH")"
  mv "$tmp" "$base/$NEW_PATH"
done

echo
echo "Done. Next steps:"
echo "  1. ./gradlew clean && ./scripts/run_pr_checks.sh"
echo "  2. Set TEAM_ID in apps/ios-app/iosApp/Configuration/Config.xcconfig to sign on a device."
echo "  3. Replace the launcher icons (Android res/, iOS Assets.xcassets/AppIcon) and the color scheme."
echo "  4. Point APP_API_BASE_URL at your backend and replace features/home with your first feature."
