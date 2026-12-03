#!/bin/sh
set -eu
cd "$(dirname "$0")"
if ! command -v java >/dev/null 2>&1; then
    echo "Bu uygulama için Java 8 veya üzerini yükleyin." >&2
    exit 1
fi
if [ ! -f dist/TavukCiftligi.jar ]; then
    sh build.sh
fi
exec java -jar dist/TavukCiftligi.jar
