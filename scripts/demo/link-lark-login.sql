-- Link a real Lark identity to a seeded employee so Lark OAuth login works
-- against the demo dataset.
--
-- The seed creates only fictional employees, so a real Lark account has no
-- `lark_user_mappings` row and `EmployeeIdentityService.resolveEmployee` rejects the
-- callback. This script records that mapping without changing application code
-- and without creating any login bypass: the backend still verifies the Lark
-- code and issues the internal JWT itself.
--
-- Usage (values come from the Lark user record; they are not stored in git):
--
--   psql "$DB_URL" \
--     -v lark_email='operator@example.com' \
--     -v open_id='ou_...' -v union_id='on_...' -v lark_user_id='...' \
--     -v employee_email='admin@minhlong.demo.local' \
--     -f scripts/demo/link-lark-login.sql
--
-- Re-running the script re-points the same open_id/union_id to the employee,
-- so it stays idempotent.
\set ON_ERROR_STOP on

BEGIN;

SELECT id AS target_employee FROM employees WHERE email = :'employee_email' \gset

\if :{?target_employee}
\else
    \echo 'no employee with email' :'employee_email'
    \quit 3
\endif

INSERT INTO lark_user_mappings
    (id, employee_id, open_id, union_id, lark_user_id, email, created_at, updated_at)
VALUES
    (gen_random_uuid(), :'target_employee', :'open_id', :'union_id', :'lark_user_id',
     :'lark_email', now(), now())
ON CONFLICT (open_id) DO UPDATE
    SET employee_id = EXCLUDED.employee_id,
        union_id = EXCLUDED.union_id,
        lark_user_id = EXCLUDED.lark_user_id,
        email = EXCLUDED.email,
        updated_at = now();

COMMIT;

SELECT m.email AS lark_email, m.open_id, e.email AS employee_email, r.name AS role
  FROM lark_user_mappings m
  JOIN employees e ON e.id = m.employee_id
  LEFT JOIN tenant_roles r ON r.id = e.role_id
 WHERE m.open_id = :'open_id';
