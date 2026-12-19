#!/bin/bash
# Usage: perf.sh <label>. For each heavy screen: cold start (am start -W), time until a data-dependent
# marker is on screen (uiautomator polling), scroll smoothness (gfxinfo), and memory (PSS).
export MSYS_NO_PATHCONV=1
ADB="${ADB:-adb}"
A() { "$ADB" "$@" </dev/null; }
PKG=com.fitdecoded.india
OUT="${PERF_OUT_DIR:-.}/perf_$1.tsv"
now() { date +%s%3N; }
printf "screen\tcold_start_ms\ttime_to_data_ms\tjank_pct\tp90_ms\tp95_ms\tpss_mb\n" > "$OUT"
while IFS='|' read -r route marker; do
  [ -z "$route" ] && continue
  best_cold=""; best_data=""
  for run in 1 2 3; do
    A shell am force-stop $PKG
    t0=$(now)
    cold=$(A shell am start -W -n $PKG/.MainActivity --es route "\"$route\"" | grep TotalTime | tr -dc '0-9')
    data=""
    for i in $(seq 1 40); do
      A shell uiautomator dump --compressed /sdcard/p.xml >/dev/null 2>&1
      if A shell grep -q -F "\"$marker" /sdcard/p.xml 2>/dev/null || A shell grep -q -F "$marker" /sdcard/p.xml 2>/dev/null; then data=$(( $(now) - t0 )); break; fi
    done
    [ -z "$data" ] && data=99999
    if [ -z "$best_data" ] || [ "$data" -lt "$best_data" ]; then best_data=$data; fi
    if [ -z "$best_cold" ] || [ "$cold" -lt "$best_cold" ]; then best_cold=$cold; fi
  done
  # Scroll smoothness: reset frame stats, fling down and up, read the summary.
  A shell dumpsys gfxinfo $PKG reset >/dev/null
  for s in 1 2 3 4; do A shell input swipe 540 1900 540 500 180; sleep 0.4; done
  for s in 1 2 3 4; do A shell input swipe 540 500 540 1900 180; sleep 0.4; done
  g=$(A shell dumpsys gfxinfo $PKG)
  jank=$(echo "$g" | grep -m1 "Janky frames:" | sed -E 's/.*\(([0-9.]+)%\).*/\1/')
  p90=$(echo "$g" | grep -m1 "90th percentile" | sed -E 's/.*: *([0-9]+)ms.*/\1/')
  p95=$(echo "$g" | grep -m1 "95th percentile" | sed -E 's/.*: *([0-9]+)ms.*/\1/')
  pss=$(A shell dumpsys meminfo $PKG | grep -m1 "TOTAL PSS" | awk '{print int($3/1024)}')
  [ -z "$pss" ] && pss=$(A shell dumpsys meminfo $PKG | grep -m1 "TOTAL" | awk '{print int($2/1024)}')
  printf "%s\t%s\t%s\t%s\t%s\t%s\t%s\n" "$route" "$best_cold" "$best_data" "$jank" "$p90" "$p95" "$pss" | tee -a "$OUT"
done <<'EOF'
home|kcal left of
fuel|Breakfast
train|Recent workouts
history|workouts logged
records|Barbell Bench Press
weight|Goal progress
progress|Weight
activity-log|Today
nutrition/insights|Logged on
reports|Report
EOF
