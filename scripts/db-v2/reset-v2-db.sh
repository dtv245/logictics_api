#!/usr/bin/env bash
set -euo pipefail

readonly COMPOSE_FILE="docker-compose.db-v2.yml"
readonly ENV_FILE=".env"
readonly PROJECT="logisticsx-db-v2"
readonly SERVICE="postgres"
readonly ADMIN_USER="logisticsx_v2_admin"
readonly ALLOWED_IMAGE="postgres:16-alpine"
readonly ALLOWED_BINDING="127.0.0.1:5434"

fail() {
  printf '%s\n' "$1" >&2
  exit 2
}

check_only=false
if [[ "$#" -eq 1 && "$1" == "--check-only" ]]; then
  check_only=true
elif [[ "$#" -ne 0 ]]; then
  fail "Usage: reset-v2-db.sh [--check-only]"
fi

case "${APP_ENV:-}" in
  development|test) ;;
  *) fail "APP_ENV must be explicitly set to development or test" ;;
esac

[[ "${ALLOW_DESTRUCTIVE_DB_RESET:-}" == "true" ]] || \
  fail "ALLOW_DESTRUCTIVE_DB_RESET must be explicitly set to true"

target="${DB_V2_RESET_TARGET:-}"
case "$target" in
  logisticsx_v2_control_dev|logisticsx_v2_tenant_a_dev|logisticsx_v2_tenant_b_dev) ;;
  *) fail "DB_V2_RESET_TARGET must name a database in the fixed DB-V2 allowlist" ;;
esac

command -v docker >/dev/null 2>&1 || fail "docker is required to verify the isolated DB-V2 target"
[[ -f "$ENV_FILE" ]] || fail "The local .env file (with DB_V2_PASSWORD) is required to verify the isolated DB-V2 container"
compose=(docker compose --env-file "$ENV_FILE" --file "$COMPOSE_FILE" --project-name "$PROJECT")
container_id="$("${compose[@]}" ps --quiet "$SERVICE")"
[[ -n "$container_id" ]] || fail "The isolated DB-V2 PostgreSQL container is not running"

identity="$(docker inspect --format '{{.Config.Image}}|{{index .Config.Labels "com.docker.compose.project"}}|{{index .Config.Labels "com.docker.compose.service"}}|{{range index .NetworkSettings.Ports "5432/tcp"}}{{.HostIp}}:{{.HostPort}}{{end}}' "$container_id")"
expected="$ALLOWED_IMAGE|$PROJECT|$SERVICE|$ALLOWED_BINDING"
[[ "$identity" == "$expected" ]] || fail "Running container identity/host binding did not match the isolated DB-V2 target"

server_identity="$("${compose[@]}" exec --no-TTY "$SERVICE" \
  psql -X -A -t -v ON_ERROR_STOP=1 --username "$ADMIN_USER" --dbname postgres \
  --command "SELECT current_database() || '|' || left(current_setting('server_version'), 2) || '|' || pg_is_in_recovery()::text")"
[[ "$server_identity" == "postgres|16|false" ]] || fail "Connected PostgreSQL server identity was not the verified DB-V2 PostgreSQL 16 maintenance database"

if [[ "$check_only" == "true" ]]; then
  printf 'Verified isolated DB-V2 target %s; no reset performed\n' "$target"
  exit 0
fi

printf 'Resetting only allowlisted development database: %s\n' "$target"
"${compose[@]}" exec --no-TTY "$SERVICE" psql -X -v ON_ERROR_STOP=1 \
  --username "$ADMIN_USER" --dbname postgres \
  --command "DROP DATABASE IF EXISTS \"$target\" WITH (FORCE)"
"${compose[@]}" exec --no-TTY "$SERVICE" psql -X -v ON_ERROR_STOP=1 \
  --username "$ADMIN_USER" --dbname postgres \
  --command "CREATE DATABASE \"$target\" OWNER $ADMIN_USER"
printf 'Created clean database: %s\n' "$target"
