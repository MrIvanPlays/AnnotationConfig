#!/usr/bin/env bash
# Summarises results.txt (written by run.sh). One line per version, format, config and operation:
#
#   <key> <median-ns> <median-alloc> <output-chars> <runs> <spread> <round-spread> [UNSTABLE(..)]
#
# The medians are of all runs. <spread> is the range of the runs' times relative to their median:
# a change smaller than it is noise. <round-spread> is the widest range of the 10 rounds within one
# run, relative to that run's time ("-" for runs from before Bench printed its rounds). UNSTABLE
# marks a benchmark whose first two passes differ by more than 10%: run it twice more.
cd "$(dirname "$0")" || exit
awk '
{ key = $2 " " $3 " " $4 " " $5; n[key]++; ns[key, n[key]] = $6; al[key, n[key]] = $7; ch[key] = $8
  if (NF >= 10) { r = ($10 - $9) / $6; if (!(key in rs) || r > rs[key]) rs[key] = r } }
function median(arr, key, cnt,   i, j, t, v) {
  for (i = 1; i <= cnt; i++) v[i] = arr[key, i]
  for (i = 1; i <= cnt; i++) for (j = i + 1; j <= cnt; j++) if (v[j] < v[i]) { t = v[i]; v[i] = v[j]; v[j] = t }
  return cnt % 2 ? v[(cnt + 1) / 2] : (v[cnt / 2] + v[cnt / 2 + 1]) / 2
}
END {
  for (key in n) {
    m = median(ns, key, n[key]); lo = hi = ns[key, 1]
    for (i = 2; i <= n[key]; i++) { if (ns[key, i] < lo) lo = ns[key, i]; if (ns[key, i] > hi) hi = ns[key, i] }
    a = ns[key, 1]; b = ns[key, 2]
    diff = (a > b ? a / b : b / a) - 1
    printf "%s %.1f %.0f %s %d %.0f%% %s %s\n", key, m, median(al, key, n[key]), ch[key], n[key],
      (hi - lo) / m * 100, (key in rs ? sprintf("%.0f%%", rs[key] * 100) : "-"),
      (n[key] >= 2 && diff > 0.10 ? "UNSTABLE(" sprintf("%.0f%%", diff * 100) ")" : "")
  }
}' results.txt | sort
