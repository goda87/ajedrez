#!/usr/bin/env bash
# The admin CLI of the Cloudflare host (plan 05b): the same commands as `server …` on the Ktor host, sent to
# POST /v1/admin/command. See docs/runbooks/backend-cloudflare.md.
#
#   AJEDREZ_API=https://ajedrez-api.<account>.workers.dev AJEDREZ_ADMIN_TOKEN=… scripts/worker-admin.sh club create "4ºB"
#   scripts/worker-admin.sh invite create <clubId> --uses 30 --days 14
#   scripts/worker-admin.sh backup                 # a backup to R2 now
#   scripts/worker-admin.sh restore backups/2026-12-13.sql   # into a NEW, empty object only
#
# The token is read from the environment, never from an argument (it would stay in the shell history).
set -euo pipefail

api="${AJEDREZ_API:-http://localhost:8787}"
token="${AJEDREZ_ADMIN_TOKEN:-}"
if [[ -z "$token" ]]; then
  echo "AJEDREZ_ADMIN_TOKEN is not set (the Worker's ADMIN_TOKEN secret)" >&2
  exit 2
fi
if [[ $# -eq 0 ]]; then
  set -- help
fi

post() {
  curl --silent --show-error --fail-with-body -X POST "$@" -H "Authorization: Bearer $token"
}

case "$1" in
  backup)
    post "$api/v1/admin/backup"
    echo
    ;;
  restore)
    [[ $# -eq 2 ]] || { echo "usage: restore <key in R2>" >&2; exit 2; }
    post "$api/v1/admin/restore?key=$(node -e 'process.stdout.write(encodeURIComponent(process.argv[1]))' "$2")"
    echo
    ;;
  *)
    body="$(node -e 'process.stdout.write(JSON.stringify({ args: process.argv.slice(1) }))' "$@")"
    result="$(post "$api/v1/admin/command" -H "Content-Type: application/json" --data-binary "$body")"
    node -e '
      const result = JSON.parse(process.argv[1]);
      for (const line of result.output) console.log(line);
      process.exit(result.exitCode);
    ' "$result"
    ;;
esac
