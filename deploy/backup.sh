#!/usr/bin/env bash
set -euo pipefail
umask 077
[[ $EUID -eq 0 ]] || { printf '%s\n' '请以管理员身份运行备份。' >&2; exit 1; }
database="${WAIMAI_BACKUP_DATABASE:-waimai}"
[[ "$database" =~ ^[A-Za-z0-9_]+$ ]] || exit 1
directory=/var/backups/waimai
install -d -m 700 "$directory"
target="$directory/$(date -u +%Y%m%dT%H%M%SZ)-$$.sql.gz"
temporary="$target.tmp"
trap 'rm -f -- "$temporary"' EXIT
# Ubuntu root uses local auth_socket. No password appears in argv.
mysqldump --user=root --protocol=socket --single-transaction --routines --triggers --no-tablespaces --set-gtid-purged=OFF "$database" | gzip > "$temporary"
gzip -t "$temporary"
mv -- "$temporary" "$target"
printf '%s\n' "$target"
