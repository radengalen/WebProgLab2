#!/bin/sh
set -eu
cd "$(dirname "$0")"
port=${1:-$(cat run/fcgi.port)}
exec java "-DFCGI_PORT=$port" -cp build:lib/fastcgi-lib.jar FastCgiServer
