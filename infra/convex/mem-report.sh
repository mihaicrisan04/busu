#!/usr/bin/env bash
# Read-only memory snapshot of the VPS and the Convex containers.
#   ssh mihais-vps 'bash -s' < infra/convex/mem-report.sh
# RSS is what is in RAM; swap is what the kernel pushed out. docker stats shows
# only RSS+cache, so a backend can look like 2 GiB while owning 7 GiB in total.
set -u

echo "== host $(date -u +%FT%TZ)"
free -m
uptime

echo
echo "== pressure (avg10 > 10 on 'some' = tasks are stalling on memory)"
cat /proc/pressure/memory

echo
echo "== swap activity, 3 samples (si/so = KiB/s swapped in/out; wa = iowait)"
vmstat 1 3 | awk 'NR==2 || NR>=3 {print $7, $8, $15, $16}' | column -t

echo
echo "== containers: RSS + swap per process"
printf '%-42s %9s %9s %9s\n' NAME RSS_MiB SWAP_MiB TOTAL_MiB
for c in $(docker ps --format '{{.Names}}' | grep -E 'convex|traefik|dokploy'); do
  pid=$(docker inspect -f '{{.State.Pid}}' "$c")
  awk -v n="$c" '/VmRSS/ {r=$2} /VmSwap/ {s=$2}
    END {printf "%-42s %9.0f %9.0f %9.0f\n", n, r/1024, s/1024, (r+s)/1024}' "/proc/$pid/status"
done

echo
echo "== docker stats"
docker stats --no-stream --format 'table {{.Name}}\t{{.MemUsage}}\t{{.CPUPerc}}'

echo
echo "== disk"
df -h / | tail -1
du -sh /var/lib/docker/volumes/busu-convex-*_data/_data /var/lib/docker/volumes/busu-convex-*_data/_data/storage/exports 2>/dev/null
ls -l /var/lib/docker/volumes/busu-convex-*_data/_data/db.sqlite3 | awk '{printf "%s %.0f MiB\n", $NF, $5/1048576}'
