#!/usr/bin/env bash
# Run a convex CLI command against a self-hosted instance.
#   ./selfhost/env.sh dev  bunx convex run cronManager:listAllCrons
#   ./selfhost/env.sh prod bunx convex deploy
set -euo pipefail

target="${1:?usage: env.sh <dev|prod> <command...>}"
shift

case "$target" in
  dev)  url="https://api.dev.busu-cluj.app" ;;
  prod) url="https://api.busu-cluj.app" ;;
  *) echo "unknown target: $target" >&2; exit 1 ;;
esac

key_file="$HOME/.convex-selfhost/$target-admin-key"
[ -r "$key_file" ] || { echo "missing admin key: $key_file" >&2; exit 1; }

unset CONVEX_DEPLOYMENT CONVEX_URL CONVEX_SITE_URL
export CONVEX_SELF_HOSTED_URL="$url"
export CONVEX_SELF_HOSTED_ADMIN_KEY="$(tr -d '\n\r' < "$key_file")"
exec "$@"
