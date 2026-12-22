-- Grant a Lark account ADMIN access by email, before its first login.
--
-- EmployeeIdentityService.resolveEmployee accepts a first Lark login when exactly one
-- lark_user_mappings row has the account's email and no open_id yet; it then
-- binds the open_id/union_id itself. This script pre-creates that row and an
-- ACTIVE office-staff employee with the ADMIN role (MODULE=ALL). No login
-- bypass: the backend still verifies the Lark code and issues its own JWT.
--
-- Usage (idempotent, single transaction):
--
--   PGPASSWORD="$DB_PASSWORD" psql -h "$DB_HOST" -p "$DB_PORT" -U "$DB_USERNAME" -d "$DB_NAME" \
--        -v login_email='someone@example.com' \
--        -v first_name='Test' -v last_name='Admin' \
--        -f scripts/demo/grant-lark-admin.sql
--
-- The email must be the one Lark reports for the account (email or
-- enterprise_email of the Lark user).
\set ON_ERROR_STOP on

\if :{?login_email}
\else
    \echo 'set -v login_email=...'
    \quit 3
\endif
\if :{?first_name}
\else
    \set first_name 'Test'
\endif
\if :{?last_name}
\else
    \set last_name 'Admin'
\endif

BEGIN;

-- ADMIN role (already present when the demo seed has run).
INSERT INTO tenant_roles (id, name, display_name, normalized_name)
SELECT gen_random_uuid(), 'ADMIN', 'Quản trị hệ thống', 'ADMIN'
WHERE NOT EXISTS (SELECT 1 FROM tenant_roles WHERE name = 'ADMIN');

INSERT INTO tenant_role_claims (id, claim_type, claim_value, role_id)
SELECT gen_random_uuid(), 'MODULE', 'ALL', r.id
  FROM tenant_roles r
 WHERE r.name = 'ADMIN'
   AND NOT EXISTS (SELECT 1 FROM tenant_role_claims c
                    WHERE c.role_id = r.id AND c.claim_type = 'MODULE' AND c.claim_value = 'ALL');

SELECT id AS admin_role FROM tenant_roles WHERE name = 'ADMIN' \gset

-- Employee: reactivate and promote if it exists, otherwise create it.
UPDATE employees
   SET status = 'ACTIVE', role_id = :'admin_role', employee_type = 'OFFICE_STAFF'
 WHERE lower(email) = lower(:'login_email');

INSERT INTO employees (id, email, first_name, last_name, salary_type, status, joined_date,
                       role_id, salary_amount, salary_currency, employee_type, created_at, created_by)
SELECT gen_random_uuid(), lower(:'login_email'), :'first_name', :'last_name', 'MONTHLY', 'ACTIVE', now(),
       :'admin_role', 0, 'VND', 'OFFICE_STAFF', now(), 'grant-lark-admin'
 WHERE NOT EXISTS (SELECT 1 FROM employees WHERE lower(email) = lower(:'login_email'));

SELECT id AS target_employee FROM employees WHERE lower(email) = lower(:'login_email') \gset

-- Exactly one mapping per email, pointing at that employee. An already bound
-- open_id is kept so later logins keep resolving by identity.
UPDATE lark_user_mappings
   SET employee_id = :'target_employee', updated_at = now()
 WHERE lower(email) = lower(:'login_email');

INSERT INTO lark_user_mappings (id, employee_id, email, created_at, updated_at)
SELECT gen_random_uuid(), :'target_employee', lower(:'login_email'), now(), now()
 WHERE NOT EXISTS (SELECT 1 FROM lark_user_mappings WHERE lower(email) = lower(:'login_email'));

COMMIT;

SELECT e.email, e.status, e.employee_type, r.name AS role,
       m.email AS mapping_email, m.open_id IS NOT NULL AS lark_bound
  FROM employees e
  JOIN tenant_roles r ON r.id = e.role_id
  JOIN lark_user_mappings m ON m.employee_id = e.id
 WHERE lower(e.email) = lower(:'login_email');
