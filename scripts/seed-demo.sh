#!/usr/bin/env bash
# Apply the demo dataset to an isolated *demo* database.
#
# This script refuses to run unless:
#   * DEMO_SEED_CONFIRM=YES
#   * the target database name contains "demo" (case-insensitive)
#   * the target database name is not one of the shared E2E / dev databases
#
# It never edits Flyway migrations, never changes application code and never
# touches auth/tenant core tables. Everything runs in one transaction.
#
# Usage:
#   DEMO_SEED_CONFIRM=YES DEMO_TENANT_DB=us_logisticsx_demo ./scripts/seed-demo.sh
#
# Connection: DB_HOST, DB_PORT, DB_USERNAME, DB_PASSWORD, the same keys the
# application uses. Exported values win; otherwise they are read from .env.
# Only the target database differs (DEMO_TENANT_DB), so DB_NAME is never used.
#
# Optional:
#   DEMO_SEED_REBUILD=YES   truncate the demo tables before inserting again.
#                           Payments cannot be deleted (financial-history guard),
#                           so a content change requires this explicit rebuild.
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/.." && pwd)"
SEED_FILE="${REPO_ROOT}/src/main/resources/db/demo/seed-demo.sql"
VERIFY_FILE="${REPO_ROOT}/scripts/demo/verify-demo.sql"

fail() { echo "REFUSED: $*" >&2; exit 1; }

[ "${DEMO_SEED_CONFIRM:-}" = "YES" ] || fail "set DEMO_SEED_CONFIRM=YES to acknowledge this writes demo data"
[ -f "${SEED_FILE}" ] || fail "missing seed file ${SEED_FILE}"

# Read KEY=value from .env without sourcing it (values may contain spaces).
env_file_value() {
  local file="${REPO_ROOT}/.env"
  [ -f "${file}" ] || return 0
  sed -n "s/^$1=//p" "${file}" | tail -n 1
}
DB_HOST="${DB_HOST:-$(env_file_value DB_HOST)}"
DB_PORT="${DB_PORT:-$(env_file_value DB_PORT)}"
DB_USERNAME="${DB_USERNAME:-$(env_file_value DB_USERNAME)}"
DB_PASSWORD="${DB_PASSWORD:-$(env_file_value DB_PASSWORD)}"
DB_HOST="${DB_HOST:-127.0.0.1}"
DB_PORT="${DB_PORT:-5433}"

DB_NAME="${DEMO_TENANT_DB:-}"
[ -n "${DB_NAME}" ] || fail "set DEMO_TENANT_DB (for example us_logisticsx_demo)"

lower_name="$(printf '%s' "${DB_NAME}" | tr '[:upper:]' '[:lower:]')"
case "${lower_name}" in
  *demo*) ;;
  *) fail "database name '${DB_NAME}' does not contain 'demo'" ;;
esac
case "${lower_name}" in
  us_logisticsx|logisticsx|logisticsx-db-v2-dev|postgres) fail "'${DB_NAME}' is a shared database, not a demo database" ;;
  *e2e*|*prod*) fail "database name '${DB_NAME}' looks like E2E/production" ;;
esac

[ -n "${DB_USERNAME}" ] || fail "set DB_USERNAME (in .env or the environment)"
[ -n "${DB_PASSWORD}" ] || fail "set DB_PASSWORD (in .env or the environment)"

export PGPASSWORD="${DB_PASSWORD}"
PSQL=(psql -h "${DB_HOST}" -p "${DB_PORT}" -U "${DB_USERNAME}" -d "${DB_NAME}" -v ON_ERROR_STOP=1 -X -q)

echo "Target: ${DB_USERNAME}@${DB_HOST}:${DB_PORT}/${DB_NAME}"
"${PSQL[@]}" -tAc "select 1" >/dev/null || fail "cannot connect to ${DB_NAME}"

if [ "${DEMO_SEED_REBUILD:-NO}" = "YES" ]; then
  echo "DEMO_SEED_REBUILD=YES -> truncating demo tables"
  "${PSQL[@]}" -c "TRUNCATE trip_stops, trip_driver_assignments, expenses, documents, notifications,
      notification_reads, payments, payment_command_events, invoice_line_items, invoices,
      trips, loads, containers, trucks, driver_licenses, driver_profiles, employees,
      tenant_role_claims, tenant_roles, terminals, customers CASCADE;"
fi

echo "Applying ${SEED_FILE} (single transaction)"
"${PSQL[@]}" -f "${SEED_FILE}"

echo "Verifying"
"${PSQL[@]}" -f "${VERIFY_FILE}"

echo "Done."
