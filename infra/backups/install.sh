#!/usr/bin/env bash
# Install or update busu-backup, as root, from a copy of infra/ (README.md).
#   install.sh vps   the nightly export to R2
#   install.sh box   the monthly restore drill and `pull` on mihais-box
set -euo pipefail

host=${1:?usage: install.sh vps|box}
infra=$(cd "$(dirname "$0")/.." && pwd)
app=/opt/busu-backup
config=/etc/busu-backup
bun_image=oven/bun:1.3.14 # the bun in mise.toml

case $host in
  vps)
    units=(busu-backup.service busu-backup.timer)
    other=(busu-backup-drill.service busu-backup-drill.timer)
    credentials=(convex-admin-key r2-access-key-id r2-secret-access-key heartbeat-url)
    settings=(R2_ENDPOINT R2_BUCKET R2_PREFIX CONVEX_URL STATE_DIR EXPORTS_GLOB)
    ;;
  box)
    units=(busu-backup-drill.service busu-backup-drill.timer)
    other=(busu-backup.service busu-backup.timer)
    credentials=(r2-access-key-id r2-secret-access-key)
    settings=(R2_ENDPOINT R2_BUCKET R2_PREFIX BACKUP_DIR)
    ;;
  *) echo "usage: install.sh vps|box" >&2; exit 2 ;;
esac

install -d -m 755 "$app"
install -m 755 "$infra/backups/busu-backup" "$infra/convex/export-manifest.py" "$app/"
install -m 644 "$infra/backups/package.json" "$infra/backups/bun.lock" "$app/"
echo "$bun_image" > "$app/bun-image"
docker run --rm -v "$app:/app" -w /app "$bun_image" bun install --frozen-lockfile --production >/dev/null
grep -m1 -o 'ghcr.io/convex/convex-backend:[0-9a-f]*' "$infra/convex/docker-compose.yml" > "$app/backend-image"

install -d -m 700 "$config" "$config/credentials"
[[ -f $config/busu-backup.conf ]] || install -m 600 "$infra/backups/busu-backup.conf.example" "$config/busu-backup.conf"
if [[ $host == box ]]; then
  # busu-history's pull reaches prod over the tailnet with this hosts file
  vps=$(tailscale ip -4 mihais-vps)
  { grep -v 'api.busu-cluj.app' /etc/hosts; echo "$vps api.busu-cluj.app"; } > "$config/hosts"
  chmod 644 "$config/hosts"
fi

# each host runs only its own job: the nightly export on the vps, the drill on the box
for unit in "${other[@]}"; do
  [[ $unit != *.timer ]] || systemctl disable --now "$unit" 2>/dev/null || true
  rm -f "/etc/systemd/system/$unit"
done
for unit in "${units[@]}"; do
  install -m 644 "$infra/backups/systemd/$unit" /etc/systemd/system/
done
systemctl daemon-reload

missing=()
for name in "${credentials[@]}"; do
  [[ -s $config/credentials/$name ]] || missing+=("credentials/$name")
done
for name in "${settings[@]}"; do
  value=$(. "$config/busu-backup.conf" && echo "${!name:-}")
  [[ -n $value && $value != *"<"* ]] || missing+=("$name in busu-backup.conf")
done
if ((${#missing[@]})); then
  echo "installed; the timer stays off until $config has: ${missing[*]}"
  exit 0
fi
systemctl enable --now "${units[1]}"
echo "installed, ${units[1]} on"
