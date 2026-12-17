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
#   DEMO_SEED_CONFIRM=YES \
#   DEMO_TENANT_DB=us_logisticsx_demo \
#   DEMO_DB_HOST=127.0.0.1 DEMO_DB_PORT=5433 \
#   DEMO_DB_USER=postgres DEMO_DB_PASSWORD=... \
#   ./scripts/seed-demo.sh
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

DB_NAME="${DEMO_TENANT_DB:-${DEMO_DB_NAME:-}}"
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

DB_HOST="${DEMO_DB_HOST:-127.0.0.1}"
DB_PORT="${DEMO_DB_PORT:-5433}"
DB_USER="${DEMO_DB_USER:-postgres}"
if [ -z "${DEMO_DB_PASSWORD:-}" ] && [ -n "${DEMO_DB_PASSWORD_FILE:-}" ] && [ -f "${DEMO_DB_PASSWORD_FILE}" ]; then
  DEMO_DB_PASSWORD="$(cat "${DEMO_DB_PASSWORD_FILE}")"
fi
[ -n "${DEMO_DB_PASSWORD:-}" ] || fail "set DEMO_DB_PASSWORD (or DEMO_DB_PASSWORD_FILE)"

export PGPASSWORD="${DEMO_DB_PASSWORD}"
PSQL=(psql -h "${DB_HOST}" -p "${DB_PORT}" -U "${DB_USER}" -d "${DB_NAME}" -v ON_ERROR_STOP=1 -X -q)

echo "Target: ${DB_USER}@${DB_HOST}:${DB_PORT}/${DB_NAME}"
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
