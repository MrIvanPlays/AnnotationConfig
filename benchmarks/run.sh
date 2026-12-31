#!/usr/bin/env bash
# Runs every benchmark in its own JVM, after setup.sh. Usage: run.sh <pass> [benchmark-filter]
# With ONLY=cur (or old), only that version is measured: after a change, the baseline is kept.
# Appends "pass version format config op ns alloc chars" lines to results.txt.
cd "$(dirname "$0")" || exit
sep=':'
case "${OSTYPE:-}" in msys* | cygwin* | win*) sep=';' ;; esac
LIBS=$(ls libs/*.jar | tr '\n' "$sep")
cp_of() { echo "out-$1$sep$LIBS$(ls $1/*.jar | tr '\n' "$sep")"; }
pass=$1
filter=${2:-.}
benchmarks=()
for op in dump load parser; do benchmarks+=("properties flat $op"); done
for f in yaml json json5 toml; do
  for c in flat nested large dotted validated custom serialized annotated; do
    for op in dump load parser; do
      # annotated writes the same text as serialized: its parser would measure the same
      [ "$c/$op" = annotated/parser ] || benchmarks+=("$f $c $op")
    done
  done
done
i=0
for b in "${benchmarks[@]}"; do
  echo "$b" | grep -Eq "$filter" || continue
  set -- $b
  # the parser runs only the format libraries; annotated uses @Serializer, which only the current
  # version has
  if [ -n "${ONLY:-}" ]; then
    versions=$ONLY
  elif [ "$3" = parser ] || [ "$2" = annotated ]; then
    versions="cur"
  elif [ $(( (i + pass) % 2 )) -eq 0 ]; then
    versions="old cur"
  else
    versions="cur old"
  fi
  i=$((i + 1))
  for v in $versions; do
    out=$(java -Xms1g -Xmx1g -cp "$(cp_of $v)" Bench $1 $2 $3 2>&1 | tail -1)
    echo "$pass $v $1 $2 $3 $out" | tee -a results.txt
  done
done
