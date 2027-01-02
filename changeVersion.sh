#!/usr/bin/env bash
set -e

if [ -z "$1" ]; then
    echo "No version specified"
    exit 1
fi

cd "$(dirname "$0")"

mvn versions:set -DnewVersion="$1" -DgenerateBackupPoms=false

# the examples name the version in development, without -SNAPSHOT
release="${1%-SNAPSHOT}"
sed -i -E "s/(\"%version%\", \")[^\"]*/\1$release/" \
    examples/src/main/java/com/mrivanplays/annotationconfig/examples/ExampleLoadConfig.java
sed -i -E "s/(Generated using AnnotationConfig v)[0-9][0-9A-Za-z.-]*/\1$release/" examples/application-config.*

# the README names the last release, which a snapshot isn't
if [ "$release" = "$1" ]; then
    sed -i -E \
        -e "s|(<version>)[^<]*(</version>)|\1$1\2|" \
        -e "s|(annotationconfig-\(type\):)[^\"]*|\1$1|" \
        README.md
fi
