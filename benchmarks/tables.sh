#!/usr/bin/env bash
# Prints the result tables and the comparison table of BENCHMARKS.md from the results of run.sh.
# A change is computed from the rounded numbers the tables show; the spread of each version is the
# range of its runs relative to their median (see summary.sh).
#
# Usage: benchmarks/tables.sh <baseline-label> <current-label>    (e.g. 3.1.2 3.2.0-SNAPSHOT)
cd "$(dirname "$0")" || exit
./summary.sh | awk -v old="$1" -v new="$2" '
function t(ns, large) { return large ? sprintf("%.2f ms", ns/1e6) : sprintf("%.2f \302\265s", ns/1e3) }
function num(ns, large) { return large ? sprintf("%.2f", ns/1e6)+0 : sprintf("%.2f", ns/1e3)+0 }
function a(b, large) { return large ? sprintf("%.1f", b/1048576) : sprintf("%.1f", b/1024) }
function commas(c,   s, r) { s = c ""; r = ""; while (length(s) > 3) { r = "," substr(s, length(s)-2) r; s = substr(s, 1, length(s)-3) } return s r }
{ v=$1; k=$2" "$3" "$4; ns[v,k]=$5; al[v,k]=$6; ch[$2" "$3]=$7; sp[v,k]=$9 }
END {
  nc = split("flat nested large dotted validated custom serialized annotated", cs, " "); split("properties yaml json json5 toml", fs, " ")
  name["properties"]="Properties"; name["yaml"]="YAML"; name["json"]="JSON"; name["json5"]="JSON5"; name["toml"]="TOML"
  cname["flat"]="Flat"; cname["nested"]="Nested"; cname["large"]="Large"; cname["dotted"]="Dotted"; cname["validated"]="Validated"; cname["custom"]="Custom"; cname["serialized"]="Serialized"; cname["annotated"]="Annotated"
  for (ci=1; ci<=nc; ci++) { c=cs[ci]; L=(c=="large")
    print "### " cname[c] " config\n"; print "| Format | Dump | Load | Parser | Allocated (dump / load) | Output |"; print "|---|---|---|---|---|---|"
    for (fi=1; fi<=5; fi++) { f=fs[fi]; if (!(("cur",f" "c" dump") in ns)) continue
      printf "| %s | %s | %s | %s | %s / %s %s | %s chars |\n", name[f], t(ns["cur",f" "c" dump"],L), t(ns["cur",f" "c" load"],L), ((("cur",f" "c" parser") in ns) ? t(ns["cur",f" "c" parser"],L) : "\342\200\224"), a(al["cur",f" "c" dump"],L), a(al["cur",f" "c" load"],L), (L?"MB":"KB"), commas(ch[f" "c]) }
    print "" }
  print "## Compared with " old "\n"; print "| Benchmark | " old " | " new " | Change | Spread (" old " / " new ") |"; print "|---|---|---|---|---|"
  for (fi=1; fi<=5; fi++) for (oi=1; oi<=2; oi++) for (ci=1; ci<=nc; ci++) { f=fs[fi]; op=(oi==1?"dump":"load"); c=cs[ci]; L=(c=="large"); k=f" "c" "op
    # annotated has no baseline: it uses @Serializer, which only the current version has
    if (!(("cur",k) in ns) || !(("old",k) in ns)) continue
    o=num(ns["old",k],L); n=num(ns["cur",k],L); r=n/o; p=sprintf("%.0f", (r-1)*100)+0
    change = r >= 2 ? sprintf("%.1f\303\227 slower", r) : (p>0?"+" p "%":(p<0?"\342\210\222" (-p) "%":"\302\261" "0%"))
    printf "| %s %s, %s | %s | %s | %s | %s / %s |\n", name[f], op, c, t(ns["old",k],L), t(ns["cur",k],L), change, sp["old",k], sp["cur",k] }
}'
