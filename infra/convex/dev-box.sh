#!/usr/bin/env bash
# Busu dev Convex on mihais-box (BUSU-120): ships this checkout's compose and brings it up.
#   infra/convex/dev-box.sh [up|down|ps|logs]
# Settings and INSTANCE_SECRET live in /etc/busu/dev.env on the box (root, 0600).
set -euo pipefail

host=mihais-box
dir=/srv/busu/convex-dev
compose="sudo docker compose -p busu-convex-dev --env-file /etc/busu/dev.env -f $dir/docker-compose.yml"

case "${1:-up}" in
  up)
    rsync -a "$(dirname "$0")/docker-compose.yml" "$host:/tmp/busu-dev-compose.yml"
    ssh "$host" "sudo install -D -m 644 /tmp/busu-dev-compose.yml $dir/docker-compose.yml && $compose up -d && $compose ps"
    ;;
  down) ssh "$host" "$compose down" ;;
  ps) ssh "$host" "$compose ps" ;;
  logs) ssh "$host" "$compose logs --since 10m backend" ;;
  *) echo "usage: $0 [up|down|ps|logs]" >&2; exit 1 ;;
esac
