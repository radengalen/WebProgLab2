#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
root=$(pwd -P)
http=${1:-24000}
fcgi=${2:-24001}
for port in "$http" "$fcgi"; do
    case "$port" in ''|*[!0-9]*|0*) echo "Invalid port" >&2; exit 1;; esac
    [ "$port" -ge 1024 ] && [ "$port" -le 65535 ] || exit 1
done
[ "$http" != "$fcgi" ] || { echo "Use two different ports" >&2; exit 1; }
mkdir -p run/mutex-dir run/fcgi-bin run/ipc
touch run/fcgi-bin/check
sed -e "s|/home/studs/sXXXXXX/httpd-root|$root/run|g" \
    -e "s|/var/www|$root/public|g" -e "s|24000|$http|g" \
    -e "s|^User www|User $(id -un)|" -e "s|^Group www|Group $(id -gn)|" \
    -e 's/DirectoryIndex index.php index.html/DirectoryIndex index.html/' \
    -e '/^LoadModule php_module/d' -e '/^[[:space:]]*ScriptAlias /d' \
    -e '/^FastCgiExternalServer/,$d' config/helios-original.conf > run/helios.conf
cat >> run/helios.conf <<CONF
FastCgiIpcDir "$root/run/ipc"
FastCgiExternalServer "$root/run/fcgi-bin/check" -host 127.0.0.1:$fcgi
Alias "/api/check" "$root/run/fcgi-bin/check"
<Directory "$root/run/fcgi-bin">
    Options ExecCGI
    AllowOverride None
    Require all granted
    SetHandler fastcgi-script
    LimitRequestBody 4096
</Directory>
CONF
printf '%s\n' "$fcgi" > run/fcgi.port
printf '%s\n' "$http" > run/http.port
echo "Generated $root/run/helios.conf (HTTP $http, Java $fcgi)"
