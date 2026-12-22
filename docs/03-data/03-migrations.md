# Lịch sử và quy trình Flyway

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Lịch sử và quy trình Flyway |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Implemented] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

Đếm từ source: 2 registry migration, 59 tenant migration có tên V...__...sql; không tính obsolete .disabled. Bằng chứng: `src/main/resources/db/migration/registry`, `src/main/resources/db/migration/tenant`.

| Lane | Version | Tên migration | Bằng chứng |
|---|---:|---|---|
| registry | 1 | create tenant registry | `src/main/resources/db/migration/registry/V1__create_tenant_registry.sql` |
| registry | 2 | create control identity membership schema | `src/main/resources/db/migration/registry/V2__create_control_identity_membership_schema.sql` |
| tenant | 1 | baseline business schema | `src/main/resources/db/migration/tenant/V1__baseline_business_schema.sql` |
| tenant | 2 | create trip driver assignments | `src/main/resources/db/migration/tenant/V2__create_trip_driver_assignments.sql` |
| tenant | 3 | add trip mileage breakdown | `src/main/resources/db/migration/tenant/V3__add_trip_mileage_breakdown.sql` |
| tenant | 4 | extend trip stops execution | `src/main/resources/db/migration/tenant/V4__extend_trip_stops_execution.sql` |
| tenant | 5 | extend expenses attribution | `src/main/resources/db/migration/tenant/V5__extend_expenses_attribution.sql` |
| tenant | 6 | create load events | `src/main/resources/db/migration/tenant/V6__create_load_events.sql` |
| tenant | 7 | create calculation snapshots | `src/main/resources/db/migration/tenant/V7__create_calculation_snapshots.sql` |
| tenant | 8 | preserve trip driver assignment history | `src/main/resources/db/migration/tenant/V8__preserve_trip_driver_assignment_history.sql` |
| tenant | 9 | create shipment costs and accessorial charges | `src/main/resources/db/migration/tenant/V9__create_shipment_costs_and_accessorial_charges.sql` |
| tenant | 10 | create driver pay and settlement tables | `src/main/resources/db/migration/tenant/V10__create_driver_pay_and_settlement_tables.sql` |
| tenant | 11 | create payroll and payslip tables | `src/main/resources/db/migration/tenant/V11__create_payroll_and_payslip_tables.sql` |
| tenant | 12 | normalize legacy audit column names | `src/main/resources/db/migration/tenant/V12__normalize_legacy_audit_column_names.sql` |
| tenant | 13 | protect settlement financial history | `src/main/resources/db/migration/tenant/V13__protect_settlement_financial_history.sql` |
| tenant | 14 | add multi jurisdiction payroll framework | `src/main/resources/db/migration/tenant/V14__add_multi_jurisdiction_payroll_framework.sql` |
| tenant | 15 | protect locked payroll history | `src/main/resources/db/migration/tenant/V15__protect_locked_payroll_history.sql` |
| tenant | 16 | preserve immutable payslip artifacts | `src/main/resources/db/migration/tenant/V16__preserve_immutable_payslip_artifacts.sql` |
| tenant | 17 | add immutable payroll payment attempts | `src/main/resources/db/migration/tenant/V17__add_immutable_payroll_payment_attempts.sql` |
| tenant | 18 | journal verified payroll payment events | `src/main/resources/db/migration/tenant/V18__journal_verified_payroll_payment_events.sql` |
| tenant | 19 | add audited manual payroll bank reconciliation | `src/main/resources/db/migration/tenant/V19__add_audited_manual_payroll_bank_reconciliation.sql` |
| tenant | 20 | complete payroll runs and zero payment disposition | `src/main/resources/db/migration/tenant/V20__complete_payroll_runs_and_zero_payment_disposition.sql` |
| tenant | 21 | create versioned customer rate policies | `src/main/resources/db/migration/tenant/V21__create_versioned_customer_rate_policies.sql` |
| tenant | 22 | add audited load pickup business date | `src/main/resources/db/migration/tenant/V22__add_audited_load_pickup_business_date.sql` |
| tenant | 23 | add immutable contract load rating mileage | `src/main/resources/db/migration/tenant/V23__add_immutable_contract_load_rating_mileage.sql` |
| tenant | 24 | create immutable accepted rating snapshots | `src/main/resources/db/migration/tenant/V24__create_immutable_accepted_rating_snapshots.sql` |
| tenant | 25 | create immutable invoice tax assessments | `src/main/resources/db/migration/tenant/V25__create_immutable_invoice_tax_assessments.sql` |
| tenant | 26 | link rated primary invoices and command audit | `src/main/resources/db/migration/tenant/V26__link_rated_primary_invoices_and_command_audit.sql` |
| tenant | 27 | enforce signed billing chains and credit caps | `src/main/resources/db/migration/tenant/V27__enforce_signed_billing_chains_and_credit_caps.sql` |
| tenant | 28 | audit settlement billing recalculations and adjustments | `src/main/resources/db/migration/tenant/V28__audit_settlement_billing_recalculations_and_adjustments.sql` |
| tenant | 29 | preserve driver settlement calculation history | `src/main/resources/db/migration/tenant/V29__preserve_driver_settlement_calculation_history.sql` |
| tenant | 30 | create immutable optimization policy and run audit | `src/main/resources/db/migration/tenant/V30__create_immutable_optimization_policy_and_run_audit.sql` |
| tenant | 31 | allow unscored infeasible optimization candidates | `src/main/resources/db/migration/tenant/V31__allow_unscored_infeasible_optimization_candidates.sql` |
| tenant | 32 | capture qualified candidate source inputs | `src/main/resources/db/migration/tenant/V32__capture_qualified_candidate_source_inputs.sql` |
| tenant | 33 | guard atomic optimization acceptance | `src/main/resources/db/migration/tenant/V33__guard_atomic_optimization_acceptance.sql` |
| tenant | 34 | capture immutable fleet history and mileage attribution | `src/main/resources/db/migration/tenant/V34__capture_immutable_fleet_history_and_mileage_attribution.sql` |
| tenant | 35 | guard fleet execution context and capture time | `src/main/resources/db/migration/tenant/V35__guard_fleet_execution_context_and_capture_time.sql` |
| tenant | 36 | add payment financial integrity and idempotency | `src/main/resources/db/migration/tenant/V36__add_payment_financial_integrity_and_idempotency.sql` |
| tenant | 37 | add optimistic locking to core entities | `src/main/resources/db/migration/tenant/V37__add_optimistic_locking_to_core_entities.sql` |
| tenant | 38 | protect payment command history | `src/main/resources/db/migration/tenant/V38__protect_payment_command_history.sql` |
| tenant | 39 | create lark user mappings | `src/main/resources/db/migration/tenant/V39__create_lark_user_mappings.sql` |
| tenant | 40 | drop internal chat tables | `src/main/resources/db/migration/tenant/V40__drop_internal_chat_tables.sql` |
| tenant | 41 | create lark event receipts | `src/main/resources/db/migration/tenant/V41__create_lark_event_receipts.sql` |
| tenant | 42 | persist lark event inbox | `src/main/resources/db/migration/tenant/V42__persist_lark_event_inbox.sql` |
| tenant | 43 | track lark base sync | `src/main/resources/db/migration/tenant/V43__track_lark_base_sync.sql` |
| tenant | 44 | create ai gap tables | `src/main/resources/db/migration/tenant/V44__create_ai_gap_tables.sql` |
| tenant | 45 | extend driver licenses and document expiry | `src/main/resources/db/migration/tenant/V45__extend_driver_licenses_and_document_expiry.sql` |
| tenant | 46 | create driver personal profile and emergency contacts | `src/main/resources/db/migration/tenant/V46__create_driver_personal_profile_and_emergency_contacts.sql` |
| tenant | 47 | create driver contracts and insurances | `src/main/resources/db/migration/tenant/V47__create_driver_contracts_and_insurances.sql` |
| tenant | 48 | create driver dependents and bank accounts | `src/main/resources/db/migration/tenant/V48__create_driver_dependents_and_bank_accounts.sql` |
| tenant | 49 | create driver operational status | `src/main/resources/db/migration/tenant/V49__create_driver_operational_status.sql` |
| tenant | 50 | create driver violations | `src/main/resources/db/migration/tenant/V50__create_driver_violations.sql` |
| tenant | 51 | add ord operational fields | `src/main/resources/db/migration/tenant/V51__add_ord_operational_fields.sql` |
| tenant | 52 | add shipment cost void audit | `src/main/resources/db/migration/tenant/V52__add_shipment_cost_void_audit.sql` |
| tenant | 53 | add expense rejection audit | `src/main/resources/db/migration/tenant/V53__add_expense_rejection_audit.sql` |
| tenant | 54 | add employee type to employees | `src/main/resources/db/migration/tenant/V54__add_employee_type_to_employees.sql` |
| tenant | 55 | preserve operational and financial history | `src/main/resources/db/migration/tenant/V55__preserve_operational_and_financial_history.sql` |
| tenant | 56 | retain load event reference history | `src/main/resources/db/migration/tenant/V56__retain_load_event_reference_history.sql` |
| tenant | 57 | add ai dispatch decision concurrency and ttl | `src/main/resources/db/migration/tenant/V57__add_ai_dispatch_decision_concurrency_and_ttl.sql` |
| tenant | 58 | allow payments without legacy tenant id | `src/main/resources/db/migration/tenant/V58__allow_payments_without_legacy_tenant_id.sql` |
| tenant | 59 | drop legacy payment tenant id | `src/main/resources/db/migration/tenant/V59__drop_legacy_payment_tenant_id.sql` |

Thêm migration: version kế tiếp trong lane đúng; chỉ forward-fix khi version đã áp dụng; chạy PostgreSQL disposable từ baseline; kiểm tra batch trên N tenant. `src/main/java/com/company/logicstic/tenancy/TenantMigrationBootstrapConfiguration.java :: migrateActiveTenants` ném lỗi nếu batch không thành công; `src/main/resources/application.yml :: spring.flyway` bật validate-on-migrate, tắt baseline-on-migrate. [Unverified] Không có lịch sử Flyway của production trong nguồn được phép.

## Q-02: V58 và V59 trong một lần deploy có ngừng dịch vụ

V58 bỏ `NOT NULL` ở `payments.tenant_id`; giữ nguyên checksum. V59 thay `guard_payment_command_state()` của V38 để không dùng cột, rồi `ALTER TABLE payments DROP COLUMN IF EXISTS tenant_id`. Các điều kiện bảo vệ lịch sử còn lại giữ nguyên. Source V1–V58 không có index/unique/constraint nào chứa cột; `pk_payments`, `fk_payments_invoices_invoice_id`, `ix_payments_invoice_id`, `uq_payments_idempotency_key` giữ nguyên. Schema drift ngoài source [Unverified], xem Q-13.

### GO/NO-GO trước khi mở dịch vụ

1. Chạy đủ năm truy vấn schema ở [runbook](../07-operations/03-runbook.md) trên **mọi** tenant và xác nhận không còn tham chiếu `payments.tenant_id`.
2. Xác nhận guard V38 đã được V59 thay thế và INSERT/UPDATE payment theo lệnh có audit hoạt động.
3. Đã sao lưu từng tenant và kiểm thử restore.
4. Đã tắt **mọi** instance cũ trước khi khởi động bản mới; tuyệt đối không rolling deploy.
5. Đã dry-run V58→V59 trên bản sao DB có dữ liệu của từng nhóm tenant.
6. `./mvnw clean verify` không có lỗi mới so với baseline HEAD sạch, PostgreSQL regression chạy.

Nếu bất kỳ điều kiện nào thiếu: NO-GO. Rollback là dừng bản mới và restore backup của từng tenant; không sửa migration đã chạy.
