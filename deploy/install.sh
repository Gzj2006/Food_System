#!/usr/bin/env bash
set -euo pipefail
if [[ $EUID -ne 0 ]]; then printf '%s\n' '需要通过云助手或管理员运行安装脚本。' >&2; exit 1; fi
bundle=$(realpath "${1:?指定解压后的交付包目录}")
[[ -f "$bundle/app.jar" && -f "$bundle/web/index.html" && -f "$bundle/deploy/waimai.service" ]]
[[ -f /etc/waimai/waimai.env ]] || { printf '%s\n' '请先按部署说明准备 /etc/waimai/waimai.env 和数据库。' >&2; exit 1; }
id waimai >/dev/null
install -d -m 755 /opt/waimai/releases
install -d -o waimai -g waimai -m 750 /var/lib/waimai
release="/opt/waimai/releases/$(date -u +%Y%m%dT%H%M%SZ)-$$"
install -d -m 755 "$release/web"
install -o root -g waimai -m 640 "$bundle/app.jar" "$release/app.jar"
cp -R "$bundle/web/." "$release/web/"
# The administrator may use umask 077. Nginx must be able to read public static files.
find "$release/web" -type d -exec chmod 755 {} +
find "$release/web" -type f -exec chmod 644 {} +
install -m 644 "$bundle/deploy/waimai.service" /etc/systemd/system/waimai.service
# Keep the previous release available for investigation. Schema migrations are forward-only.
previous=$(readlink -f /opt/waimai/current || true)
ln -s "$release" /opt/waimai/current.next
mv -Tf /opt/waimai/current.next /opt/waimai/current
systemctl daemon-reload
systemctl enable waimai
systemctl restart waimai
healthy=0
for attempt in {1..30}; do
    if curl -fsS http://127.0.0.1:8080/api/v1/health >/dev/null; then healthy=1; break; fi
    sleep 2
done
if [[ $healthy -ne 1 ]]; then
    printf '%s\n' '应用启动未通过健康检查，请查看 journalctl -u waimai。'
    printf 'Previous release: %s\n' "$previous"
    exit 1
fi
# Validate the new Nginx configuration before replacing the enabled site.
temporary=$(mktemp /etc/nginx/waimai-check.XXXXXX)
trap 'rm -f -- "$temporary"' EXIT
printf 'events {}\nhttp { include /etc/nginx/mime.types; include %s; }\n' "$bundle/deploy/nginx.conf" > "$temporary"
nginx -t -c "$temporary"
install -m 644 "$bundle/deploy/nginx.conf" /etc/nginx/sites-available/waimai
# Replace only the exact temporary localhost stub created during ECS initialization.
if [[ -f /etc/nginx/sites-enabled/default ]]; then
    initial=$(tr -d '[:space:]' < /etc/nginx/sites-enabled/default)
    expected='server{listen127.0.0.1:8081;location=/health{return200"ok";}location/{return404;}}'
    if [[ "$initial" == "$expected" ]]; then
        mv /etc/nginx/sites-enabled/default "/etc/nginx/sites-available/waimai-bootstrap-$(basename "$release")"
    fi
fi
ln -sfn /etc/nginx/sites-available/waimai /etc/nginx/sites-enabled/waimai
nginx -t
systemctl reload nginx
proxy_healthy=0
for attempt in {1..15}; do
    if curl -fsS http://127.0.0.1:8081/api/v1/health >/dev/null; then proxy_healthy=1; break; fi
    sleep 1
done
[[ $proxy_healthy -eq 1 ]]
curl -fsS http://127.0.0.1:8081/ >/dev/null
printf '\n%s\n' '应用与 Nginx 已通过本机检查。公网入口仍需按部署方案配置。'
