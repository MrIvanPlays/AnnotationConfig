#!/usr/bin/env bash
# Prepares a benchmark run: copies the jars of the current modules to cur/ (build them first with
# `mvn -o install -DskipTests`), builds the baseline version from its tag into old/, copies the
# libraries from the local Maven repository to libs/ and compiles Bench against both versions.
#
# Usage: benchmarks/setup.sh [baseline-tag]    (default: 3.1.2)
set -euo pipefail
cd "$(dirname "$0")"
tag=${1:-3.1.2}
m2=${M2_REPO:-$HOME/.m2/repository}
sep=':'
case "${OSTYPE:-}" in msys* | cygwin* | win*) sep=';' ;; esac

# the version of a property in the poms of a commit ("" for the working tree)
property() {
  local commit=$1 name=$2 pom
  for pom in pom.xml yaml/pom.xml json/pom.xml toml/pom.xml; do
    if [ -z "$commit" ]; then cat "../$pom"; else git -C .. show "$commit:$pom"; fi
  done | sed -n "s:.*<$name>\(.*\)</$name>.*:\1:p" | head -1
}

# both versions run with the same libraries, so they must depend on the same ones
for name in snakeyaml.version gson.version jackson.version jspecify.version; do
  if [ "$(property "" $name)" != "$(property "$tag" $name)" ]; then
    echo "$name differs between the working tree and $tag; benchmark them with their own libraries" >&2
    exit 1
  fi
done

rm -rf cur old libs out-cur out-old build
mkdir -p cur old libs build
for module in core json toml yaml; do
  cp "$(ls ../$module/target/annotationconfig-$module-*.jar | grep -v 'sources\|javadoc')" cur/
done

git -C .. archive "$tag" | tar -x -C build
(cd build && mvn -o -q package -Dmaven.test.skip=true)
for module in core json toml yaml; do
  cp "build/$module/target/annotationconfig-$module-$tag.jar" old/
done

jackson=$(property "" jackson.version)
for jar in \
  "org/yaml/snakeyaml/$(property "" snakeyaml.version)" \
  "com/google/code/gson/gson/$(property "" gson.version)" \
  "com/fasterxml/jackson/dataformat/jackson-dataformat-toml/$jackson" \
  "com/fasterxml/jackson/core/jackson-databind/$jackson" \
  "com/fasterxml/jackson/core/jackson-core/$jackson" \
  "com/fasterxml/jackson/core/jackson-annotations/${jackson%.*}" \
  "org/jspecify/jspecify/$(property "" jspecify.version)"; do
  cp "$(ls "$m2/$jar"/*.jar | grep -v 'sources\|javadoc')" libs/
done

libs=$(ls libs/*.jar | tr '\n' "$sep")
for version in old cur; do
  # each version has its own custom config, with its own custom annotation API
  sources="Bench.java custom/$version/Custom.java"
  # Annotated uses @Serializer (3.2.0), which the baseline doesn't have
  if [ "$version" = cur ]; then sources="$sources Annotated.java"; fi
  javac -d "out-$version" -cp "$libs$(ls $version/*.jar | tr '\n' "$sep")" $sources
done
echo "Ready: benchmarks/run.sh 1 && benchmarks/run.sh 2"
