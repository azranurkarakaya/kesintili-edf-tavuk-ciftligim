#!/bin/sh
set -eu
cd "$(dirname "$0")"
if ! command -v javac >/dev/null 2>&1; then
    echo "Derlemek için Java JDK 8 veya üzeri gerekli. Hazır JAR için Java 8+ yeterlidir." >&2
    exit 1
fi
mkdir -p build/classes dist
case "$(javac -version 2>&1)" in
    "javac 1.8."*) javac -encoding UTF-8 -source 8 -target 8 -d build/classes src/farm/*.java ;;
    *) javac -encoding UTF-8 --release 8 -Xlint:-options -d build/classes src/farm/*.java ;;
esac
jar cfm dist/TavukCiftligi.jar scripts/MANIFEST.MF -C build/classes farm
echo "Hazır: dist/TavukCiftligi.jar"
