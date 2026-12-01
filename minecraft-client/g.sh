#!/usr/bin/env bash
# Runs the Gradle wrapper with the JDK and socket temp dir this machine needs.
cd "$(dirname "$0")"
export JAVA_HOME="${AIR_JDK:-$HOME/.gradle/jdks/eclipse_adoptium-25-amd64-windows.2}"
mkdir -p ../.tmp
export JAVA_TOOL_OPTIONS="-Djdk.net.unixdomain.tmpdir=$(cd ../.tmp && pwd -W 2>/dev/null || pwd)"
exec ./gradlew "$@"
