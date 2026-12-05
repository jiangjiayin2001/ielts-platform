#!/bin/sh
set -eu

password_file=/run/secrets/redis_password
if [ ! -s "$password_file" ]; then
  echo "Redis password secret is missing or empty" >&2
  exit 1
fi

umask 077
config=/tmp/redis-secure.conf
cat > "$config" <<EOF
bind 0.0.0.0
protected-mode yes
port 6379
dir /data
appendonly yes
appendfsync everysec
save 900 1
save 300 10
save 60 10000
maxmemory 256mb
maxmemory-policy noeviction
requirepass $(cat "$password_file")
EOF

exec redis-server "$config"