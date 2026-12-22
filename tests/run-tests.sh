#!/bin/sh
set -eu
ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
mkdir -p "$ROOT/build"
javac -cp "$ROOT/lib/fastcgi-lib.jar" -encoding UTF-8 -d "$ROOT/build" "$ROOT"/src/*.java "$ROOT"/tests/*.java
java -cp "$ROOT/build:$ROOT/lib/fastcgi-lib.jar" PointServiceTest
java -cp "$ROOT/build:$ROOT/lib/fastcgi-lib.jar" FastCgiProtocolTest
