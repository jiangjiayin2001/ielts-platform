#!/usr/bin/env bash
set -Eeuo pipefail

MYSQL_SOCKET=/var/run/mysqld/mysqld.sock
EXPECTED_DATABASE=ielts_platform
SECRET_PATTERN='^[A-Za-z0-9_-]{32,128}$'

: "${MYSQL_ROOT_PASSWORD:?MYSQL_ROOT_PASSWORD is required}"
: "${MYSQL_DATABASE:?MYSQL_DATABASE is required}"

if [[ "$MYSQL_DATABASE" != "$EXPECTED_DATABASE" ]]; then
  echo "Unexpected MYSQL_DATABASE value" >&2
  exit 1
fi

for secret_file in /run/secrets/mysql_app_password /run/secrets/mysql_migrator_password; do
  if [[ ! -f "$secret_file" ]]; then
    echo "Missing database secret file: $secret_file" >&2
    exit 1
  fi
done

APP_PASSWORD="$(cat /run/secrets/mysql_app_password)"
MIGRATOR_PASSWORD="$(cat /run/secrets/mysql_migrator_password)"

for value in "$MYSQL_ROOT_PASSWORD" "$APP_PASSWORD" "$MIGRATOR_PASSWORD"; do
  if [[ ! "$value" =~ $SECRET_PATTERN ]]; then
    echo "Invalid database secret format" >&2
    exit 1
  fi
done

if [[ "$APP_PASSWORD" == "$MIGRATOR_PASSWORD" ]] || \
   [[ "$APP_PASSWORD" == "$MYSQL_ROOT_PASSWORD" ]] || \
   [[ "$MIGRATOR_PASSWORD" == "$MYSQL_ROOT_PASSWORD" ]]; then
  echo "Database account secrets must be distinct" >&2
  exit 1
fi

export MYSQL_PWD="$MYSQL_ROOT_PASSWORD"
mysql \
  --protocol=socket \
  --socket="$MYSQL_SOCKET" \
  --user=root \
  --host=localhost \
  --database=mysql <<SQL
CREATE DATABASE IF NOT EXISTS \`ielts_platform\`
  CHARACTER SET utf8mb4
  COLLATE utf8mb4_0900_ai_ci;

ALTER DATABASE \`ielts_platform\`
  CHARACTER SET utf8mb4
  COLLATE utf8mb4_0900_ai_ci;

CREATE USER IF NOT EXISTS 'ielts_app'@'%'
  IDENTIFIED BY '${APP_PASSWORD}';

CREATE USER IF NOT EXISTS 'ielts_migrator'@'%'
  IDENTIFIED BY '${MIGRATOR_PASSWORD}';

GRANT SELECT, INSERT, UPDATE, DELETE
  ON \`ielts_platform\`.*
  TO 'ielts_app'@'%';

GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, DROP, INDEX, REFERENCES
  ON \`ielts_platform\`.*
  TO 'ielts_migrator'@'%';
SQL

unset MYSQL_PWD APP_PASSWORD MIGRATOR_PASSWORD