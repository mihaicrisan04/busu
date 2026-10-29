#!/usr/bin/env bash
# Install or update the backup job on mihais-box, as root, from a copy of infra/ (README.md).
set -euo pipefail

infra=$(cd "$(dirname "$0")/.." && pwd)
app=/opt/busu-backup
config=/etc/busu-backup

install -d -m 755 "$app" "$app/bin"
install -m 755 "$infra/backups/busu-backup" "$infra/convex/export-manifest.py" "$app/"
install -m 644 "$infra/backups/package.json" "$infra/backups/bun.lock" "$app/"
# root has no mise: a pinned copy of mihai's bun, so the nightly tool upgrade can't change the job under it
install -m 755 "$(runuser -l mihai -c 'mise which bun')" "$app/bin/bun"
(cd "$app" && bin/bun install --frozen-lockfile --production >/dev/null)
grep -m1 -o 'ghcr.io/convex/convex-backend:[0-9a-f]*' "$infra/convex/docker-compose.yml" > "$app/backend-image"

install -d -m 700 "$config" "$config/credentials"
[[ -f $config/busu-backup.conf ]] || install -m 600 "$infra/backups/busu-backup.conf.example" "$config/busu-backup.conf"
vps=$(tailscale ip -4 mihais-vps)
{ grep -v 'api.busu-cluj.app' /etc/hosts; echo "$vps api.busu-cluj.app"; } > "$config/hosts"
chmod 644 "$config/hosts"

install -m 644 "$infra"/backups/systemd/* /etc/systemd/system/
systemctl daemon-reload

missing=()
for name in convex-admin-key restic-password r2-access-key-id r2-secret-access-key heartbeat-url; do
  [[ -s $config/credentials/$name ]] || missing+=("credentials/$name")
done
grep -q '<cloudflare-account-id>' "$config/busu-backup.conf" && missing+=("RESTIC_REPOSITORY in busu-backup.conf")
if ((${#missing[@]})); then
  echo "installed; timers stay off until $config has: ${missing[*]}"
  exit 0
fi
systemctl enable --now busu-backup.timer busu-backup-maintain.timer busu-backup-drill.timer
echo "installed, timers on"
