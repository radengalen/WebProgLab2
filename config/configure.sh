#!/bin/sh
set -eu
ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
HTTP_PORT=${1:-18080}
FCGI_PORT=${2:-19000}
MODULES=${3:-/usr/libexec/apache2}
MIME_TYPES=${4:-/etc/apache2/mime.types}
LISTEN=${5:-127.0.0.1}
mkdir -p "$ROOT/run"
# Use a delimiter unlikely to occur in standard absolute paths.
sed -e "s|@PROJECT@|$ROOT|g" \
    -e "s|@LISTEN@|$LISTEN|g" \
    -e "s|@HTTP_PORT@|$HTTP_PORT|g" \
    -e "s|@FCGI_PORT@|$FCGI_PORT|g" \
    -e "s|@MODULES@|$MODULES|g" \
    -e "s|@MIME_TYPES@|$MIME_TYPES|g" \
    "$ROOT/config/httpd.conf.template" > "$ROOT/run/httpd.conf"
printf 'Generated %s\n' "$ROOT/run/httpd.conf"
