#!/bin/sh
# Checks the Kotlin formatting with ktlint, using the settings in .editorconfig. Needs only Java.
#
#     tools/check.sh        report what is wrong
#     tools/check.sh -F     fix what can be fixed
#
# The jar is downloaded once to the build folder and checked against the SHA-256 below. To move
# to a newer ktlint, change the version and the checksum together.
set -eu
VERSION=1.8.0
SHA256=369ad2b789f95a011f807e1fcb690ccef80bd7cd014fd139e73ae82dcc0baeab
cd "$(dirname "$0")/.."
jar="build/tools/ktlint-cli-$VERSION-all.jar"
if [ ! -f "$jar" ]; then
    mkdir -p build/tools
    # Maven Central now and then answers "too many requests": try again a few times before giving up.
    curl -sSfL --retry 5 --retry-delay 10 -o "$jar.part" "https://repo1.maven.org/maven2/com/pinterest/ktlint/ktlint-cli/$VERSION/ktlint-cli-$VERSION-all.jar"
    mv "$jar.part" "$jar"
fi
if command -v sha256sum >/dev/null 2>&1; then
    actual=$(sha256sum "$jar" | cut -d' ' -f1)
else
    actual=$(shasum -a 256 "$jar" | cut -d' ' -f1)
fi
if [ "$actual" != "$SHA256" ]; then
    echo "ktlint jar has the wrong checksum: $actual" >&2
    rm -f "$jar"
    exit 1
fi
exec java -jar "$jar" "$@" "app/src/**/*.kt" "*.kts" "app/*.kts"
