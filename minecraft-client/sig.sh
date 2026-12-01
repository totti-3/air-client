#!/usr/bin/env bash
# Dev helper: inspect real signatures on a supported version's compile classpath.
#   ./sig.sh 26.3 [-p] net.minecraft.client.Minecraft ...
#   ./sig.sh 26.3 --find 'HudElement|KeyMapping'
cd "$(dirname "$0")"
V="$1"; shift
J="$HOME/.gradle/jdks/eclipse_adoptium-25-amd64-windows.2/bin"
CP=$(cat "build/cp-mc${V//./_}.txt")
if [ "$1" = "--find" ]; then
  echo "$CP" | tr ';' '\n' | grep -iE "minecraft|fabric" | while read -r j; do
    [ -f "$j" ] && "$J/jar" tf "$j" 2>/dev/null | grep -E "$2" | sed "s|^|$(basename "$j" | cut -c1-30): |"
  done
  exit 0
fi
"$J/javap" -cp "$CP" "$@"
