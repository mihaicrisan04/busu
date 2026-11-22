#!/usr/bin/env bash
# Install or update the history pull on mihais-box, as root, from a copy of the repo (README.md).
set -euo pipefail

repo=$(cd "$(dirname "$0")/../.." && pwd)
app=/opt/busu-history
config=/etc/busu-history
data=/srv/busu/history

rm -rf "$app/src"
install -d -m 755 "$app" "$app/bin" "$app/src"
install -m 755 "$repo/infra/history/busu-history" "$app/"
install -m 644 "$repo/packages/history/package.json" "$app/"
install -m 644 "$repo"/packages/history/src/*.ts "$app/src/"
rm -f "$app"/src/*.test.ts
# root has no mise: a pinned copy of mihai's bun, so the nightly tool upgrade can't change the job under it
install -m 755 "$(runuser -l mihai -c 'mise which bun')" "$app/bin/bun"
(cd "$app" && bin/bun install --production >/dev/null)
ln -sf "$app/busu-history" /usr/local/bin/busu-history

install -d -m 700 "$config" "$config/credentials" "$data"
[[ -f $config/busu-history.conf ]] || install -m 600 "$repo/infra/history/busu-history.conf.example" "$config/busu-history.conf"
account=$(grep -o '//[0-9a-f]*\.r2\.' /etc/busu-backup/busu-backup.conf 2>/dev/null | tr -d '/.' | sed 's/r2$//' || true)
[[ -z $account ]] || sed -i "s/<cloudflare-account-id>/$account/" "$config/busu-history.conf"

install -m 644 "$repo"/infra/history/systemd/* /etc/systemd/system/
systemctl daemon-reload

missing=()
for name in convex-admin-key heartbeat-url; do
  [[ -s $config/credentials/$name ]] || missing+=("credentials/$name")
done
grep -q '<cloudflare-account-id>' "$config/busu-history.conf" && missing+=("R2_ENDPOINT in busu-history.conf")
if ((${#missing[@]})); then
  echo "installed; timers stay off until $config has: ${missing[*]}"
  exit 0
fi
systemctl enable --now busu-history-pull.timer busu-history-archive.timer
echo "installed, timers on"
