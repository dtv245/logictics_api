# Evidence TASK-05 — transaction integrity, idempotency, optimistic locking

- **Status:** TASK-05 is IN_PROGRESS; `approved=false`. TASK-01 is DONE/approved=true. Subtask 05a is recorded below as READY_FOR_REVIEW; TASKS.json has no child-task status field.
- **Goal:** prevent duplicate commands and partial writes across Loads, Trips, and Payments; document idempotency scope, isolation, and lock order.
- **Safety:** TASK-05a added new pure Java support classes and unit tests only. No existing controller, service, exception handler, migration, database schema, or database data was changed. `us_logisticsx` was not used.

## Files inspected

- `src/main/java/com/company/logicstic/service/{LoadService,TripService,TripExecutionService,PaymentService}.java`
- `src/main/java/com/company/logicstic/repository/{LoadRepository,TripRepository,PaymentCommandRepository,PaymentRepository,InvoiceRepository}.java`
- `src/main/java/com/company/logicstic/entity/{Load,Trip,TripStop,TripDriverAssignment,Payment}.java`
- `src/main/java/com/company/logicstic/dto/load/UpdateLoadRequest.java`, `dto/trip/UpdateTripRequest.java`, `dto/{load,trip}/*View.java`, `common/ExpectedVersionGuard.java`, `exception/GlobalExceptionHandler.java`
- `src/main/resources/db/migration/tenant/V36__add_payment_financial_integrity_and_idempotency.sql`, `V37__add_optimistic_locking_to_core_entities.sql`, `V38__protect_payment_command_history.sql`
- Relevant tests: `PaymentCommandPostgresTest`, `CoreStaleVersionPostgresTest`, `LoadPickupBusinessDatePostgresTest`, `PaymentIntegrityTest`, `TripExecutionServiceTest`, `LoadTripPersistenceBoundaryTest`, `OptimisticLockingConcurrencyTest`.

## Mutation matrix and findings

| Command | Transaction / concurrency boundary | Idempotency / rollback | Result |
|---|---|---|---|
| Load create | `@Transactional`; `saveAndFlush` + pickup-date audit capture + second flush share the transaction; synchronous event publication follows. | Invalid unauthorized audited date rolls back and leaves zero Load rows. No request key/fingerprint exists for retry. | Partial writes are covered; create retry is not idempotent. |
| Load update | Locks row with `findByIdForUpdate`, compares caller `expectedVersion`, validates and writes in one transaction. `Load` has `@Version`; stale version maps to 409. | Pickup-date audit is in the same transaction. | Stale update rejected; verified by PostgreSQL concurrency tests. |
| Load truck assignment | `LoadService.assignTruck` locks and updates a versioned Load; used from AI dispatch. | No explicit command idempotency key. AI decision guards are separate and belong to later AI-dispatch scope. | No change made. |
| Trip create | `@Transactional`; one new Trip row, version initialized by the entity. | No request key/fingerprint exists for retry. | Repeated POST requests are indistinguishable from intentionally creating distinct Trips. |
| Trip update | `@Transactional`, entity `@Version`, caller `expectedVersion`; concurrent stale flush is normalized to 409. | Same-payload retry with old version conflicts rather than replaying. | Lost update prevented and verified. |
| TripStop lifecycle / driver assignment | Transactional service methods exist, but `TripStop` and `TripDriverAssignment` currently have no `@Version`; state/overlap concurrency is handled in TASK-03/TASK-09 scope. | No safe cross-task change made. | Explicitly deferred to those contracts. |
| Payment create | Transactional; PostgreSQL advisory transaction lock on `PAYMENT_CREATE:<key>`, then idempotency lookup, then invoice `FOR UPDATE`; validates balance and currency; inserts payment and audit atomically. Unique partial key index backs the lock. | Exact normalized input fingerprint replays same payment; same key/different payload returns 409. Invoice lock serializes different keys and prevents over-reservation. Tenant scope is physical DB. | Existing behavior passes retry/concurrency/rollback tests. |
| Payment metadata/cancel/delete | Locks invoice first, then reads payment; JPA `@Version` and append-only command event; DB guard requires one version advance and matching audit. Physical delete is forbidden. | Cancellation retry is idempotent and emits one audit; command and audit roll back together. | Existing safeguards pass tests. |

`Load` and `Trip` have `@Version`; update request DTOs require `expectedVersion`; 409 responses preserve structured conflict codes. PostgreSQL tests cover stale forms and overlapping Trip updates. Payment idempotency is explicit and DB-backed.

## Validation run

- **Command:** `./mvnw -o -Dtest=PaymentCommandPostgresTest,CoreStaleVersionPostgresTest,LoadPickupBusinessDatePostgresTest,PaymentIntegrityTest,TripExecutionServiceTest,LoadTripPersistenceBoundaryTest,OptimisticLockingConcurrencyTest test`
- **Runtime:** Java 21; disposable PostgreSQL 16.15; Flyway V1–V54 on isolated test tenant databases.
- **Actual output:** 7 classes; respectively 6, 4, 10, 7, 9, 3, and 6 tests; aggregate 45 tests, 0 failures, 0 errors, 0 skipped; `BUILD SUCCESS`. Test log: `/tmp/logisticsx-task05-expanded-20261105220143-d58509/maven.log`.
- Scenarios include duplicate same-key replay, key/payload conflict, concurrent same-key and different-key invoice reservation, rollback of payment plus audit, stale Load/Trip versions, an overlapping Trip update, Load audit rollback, and entity/version/error contracts.
- Full suite was not rerun. TASK-28's existing clean-suite baseline remains 2 failures and 9 errors (see `evidence/TASK-28.md`).

## Status, impact, rollback, and review

- Dependency TASK-01 đã được người dùng xác nhận lại ngày 2026-11-07.
- ADR-003: người dùng đã đọc và chấp nhận nguyên văn ngày 2026-11-07. Quyết định nghiệp vụ được ghi nhận.
- Confirmed gap remains at the HTTP boundary: Load and Trip create endpoints do not yet read or act on `Idempotency-Key`; TASK-05a intentionally does not integrate into endpoints. A retry can still create another row until TASK-05d1. Identical Trip payloads may represent distinct valid Trips; payload equality is not a deduplication rule.
- **Status:** TASK-05 is now IN_PROGRESS for the approved implementation sequence. TASK-05a is READY_FOR_REVIEW in this evidence, with `approved=false`; no acceptance is claimed. Because `validate_backlog.py` accepts exactly TASK-01 through TASK-28 and a matching task spec for each, child IDs cannot be added without changing workflow tooling. The single canonical active task is therefore parent TASK-05; the child-level review state is documented here.
- No database, schema, or migration changes were made; no financial history or target runtime object was touched. Rollback for 05a is to remove its three new source/test files; no data rollback is needed.
- GitNexus route impact was attempted before editing but failed because the stored index is version 42 and the installed runtime expects version 40. The fallback source search confirmed the controller/service/envelope path below. No existing class or method was edited.
- Reviewer result: the selected unit/regression tests passed; no independent code review or human acceptance of implementation is claimed. ADR-003 human acceptance is recorded separately.
- Next: TASK-05b is independent and read-only; before TASK-05c, user approval of its migration-version reconciliation is required. TASK-05c also requires approval of the proposed SQL before a migration file is created. Payment and versioned-update controls remain covered by prior evidence.

## TASK-05a — request identity and fingerprint

- **Subtask status:** READY_FOR_REVIEW; not approved. **Canonical status:** parent TASK-05 is IN_PROGRESS / `approved=false`; `TASKS.json` does not support child-task status records.
- **05d1 connection points found:** POST routes are `/api/loads` (`LoadController.create`, lines 60–66) and `/api/trips` (`TripController.create`, lines 58–64). Each controller calls its service to obtain `LoadView`/`TripView`, then creates `ApiResponse.success(data, request)`. For replay, 05d1 should preserve the stable `data` snapshot and create a new envelope so `ResponseMeta` gets a fresh timestamp/request ID; do not persist/replay the old envelope metadata. Add optional `@RequestHeader("Idempotency-Key")` at those controller methods in 05d1, not in 05a.
- `CurrentUserService.requireMappedEmployee()` returns `CurrentUserResponse.employeeId()` and rejects a missing mapping. Neither `LoadService` nor `TripService` currently injects/uses `CurrentUserService`; 05d1 must add actor resolution before idempotency lookup and use this employee ID as `actor_id`.
- Invalid key throws `ApiException(BAD_REQUEST, IDEMPOTENCY_KEY_INVALID, ...)` with an `ApiError` field of `Idempotency-Key`. Existing `GlobalExceptionHandler.handleApiException` maps it to `ApiProblemResponse`; the unit test calls this mapping directly. No controller or handler change was made.
- **Files added:** `src/main/java/com/company/logicstic/common/idempotency/IdempotencyKeyValidator.java` (optional 8–128 ASCII key validation, no trimming, structured 400); `IdempotencyIdentity.java` (actor + ADR operation + key scope, optional-key factory, redacted `toString`); `IdempotencyFingerprintService.java` (request JSON conversion, explicit server-generated-field exclusion, delegation to the existing stable SHA-256 canonicalizer); `src/test/java/com/company/logicstic/common/idempotency/IdempotencySupportTest.java`.
- **Covered cases:** valid min/max key; too short/long and disallowed characters; missing key yields no idempotency identity; API 400 problem envelope; reordered JSON keys and `BigDecimal` scale (`1.0`/`1.00`) preserve fingerprint; real input changes alter fingerprint; explicitly excluded server fields do not affect hash; identical Trip payloads have equal fingerprints but distinct keys produce distinct request identities.
- **Build/test:** the default-JDK run initially failed before test compilation with `release version 21 not supported`. Running with `/usr/lib/jvm/java-21-openjdk-amd64` selected explicitly compiled all main and test sources and passed. Exact final command: `JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 PATH=/usr/lib/jvm/java-21-openjdk-amd64/bin:$PATH ./mvnw clean -Dtest=IdempotencySupportTest,RatingFingerprintServiceTest,RestApiStandardizationContractTest,ApiResponseTests,CurrentUserServiceTest,ErrorResponseCompatibilityTest test` — BUILD SUCCESS; 6 classes, 30 tests, 0 failures, 0 errors, 0 skipped.
- **Database tests:** NOT_RUN. 05a uses no persistence; database/migration, tenant-isolation and concurrency cases in the 14-case plan belong to later tasks and were not executed. No connection to `us_logisticsx` was made.
- **Open points for later tasks:** hash only the pre-service request DTO (not entity, response view, or envelope). That DTO contains client-supplied fields; the fingerprint utility supports explicit exclusion if a future request representation includes server-generated properties. Replay serialization/storage and HTTP header integration remain for 05c/05d1. No contract, API, or migration changes were made in 05a.

## Proposed TASK-05 TEST PLAN — not run

Áp dụng cho cả POST /loads và POST /trips:
1. Cùng key + cùng payload: chỉ 1 bản ghi; data giống nhau; envelope mới (request ID khác); có header Idempotent-Replayed: true; không có Location.
2. Cùng key + khác payload: 409 IDEMPOTENCY_KEY_REUSED.
3. **[Yêu cầu PostgreSQL thật; H2 không đủ]** Hai request đồng thời cùng key: chỉ 1 bản ghi; request thứ hai replay, hoặc 409 IDEMPOTENCY_IN_PROGRESS + Retry-After nếu quá thời gian chờ. Phải kiểm chứng advisory transaction lock và giới hạn chờ trên PostgreSQL.
4. Không có key, hai Trip payload giống nhau: tạo 2 bản ghi (giữ hành vi hiện tại).
5. Key sai định dạng: 400.
6. Hai actor khác nhau dùng cùng key: độc lập nhau.
7. Isolation giữa các tenant.
8. **[Yêu cầu PostgreSQL thật; H2 không đủ]** Key đã hết hạn: xử lý như lệnh mới, không lỗi unique, record cũ bị thay.
9. **[Yêu cầu PostgreSQL thật; H2 không đủ]** Job dọn dẹp chạy song song với request dùng lại key hết hạn: không deadlock, kết quả đúng; kiểm chứng `FOR UPDATE SKIP LOCKED`.
10. TTL cấu hình dưới 24 giờ hoặc trên 7 ngày: ứng dụng không khởi động.
11. Thiếu employee mapping: bị từ chối, không tạo record idempotency.
12. **[Yêu cầu PostgreSQL thật; H2 không đủ]** Tạo Load/Trip lỗi giữa chừng: không còn record idempotency (rollback cùng transaction).
13. CORS: preflight cho phép Idempotency-Key; Idempotent-Replayed được expose.
14. RestApiStandardizationContractTest: POST Load/Trip vẫn không trả Location (giữ pass).

Các ca 3, 8, 9 và 12 bắt buộc chạy với PostgreSQL thật vì xác minh advisory lock, xử lý unique/transaction khi thay record hết hạn, `FOR UPDATE SKIP LOCKED` và rollback trên transaction của PostgreSQL. H2 không được tính là bằng chứng thay thế. Dùng PostgreSQL Testcontainers hoặc container PostgreSQL riêng dành cho test; tuyệt đối không dùng database `us_logisticsx`. Nếu máy không có Docker/Testcontainers runtime, ghi ca tương ứng là BLOCKED/NOT_RUN kèm nguyên nhân; không bỏ ca khỏi báo cáo.

## User-approved TASK-05 breakdown — 2026-11-07

Người dùng đã duyệt cách chia task ngày 2026-11-07, dựa trên ADR-003 đã Accepted. Danh sách dưới đây là bản phân rã được duyệt để bàn giao; hiện chưa được thêm thành task records trong `TASKS.json` vì validator chỉ chấp nhận đúng 28 ID chuẩn và task spec tương ứng. Không có task con nào được đặt trạng thái hoặc `approved` trong backlog.

| Task con | Phạm vi | Dependency | Ca test được giao / gate riêng |
|---|---|---|---|
| TASK-05a | Request identity và fingerprint; code thuần, không truy cập DB. | Độc lập. | Unit test key, fingerprint và request không có key. |
| TASK-05b | Đối chiếu version migration chỉ đọc, chạy độc lập với 05a. | Độc lập. | Báo cáo version phải được người dùng duyệt trước khi bắt đầu 05c. |
| TASK-05c | Tenant persistence. | TASK-05b và phê duyệt báo cáo 05b. | Ca 7 và test migration qua `TenantMigrationService`. Kiểm lại source migration head ngay trước khi soạn SQL; xin duyệt nội dung SQL trước khi tạo file migration; nêu rõ cách xử lý trùng version nếu TASK-26 cũng thêm migration. |
| TASK-05d1 | Luồng chính: advisory lock có giới hạn chờ, replay, hai lỗi 409, rollback cùng transaction, giữ contract không có `Location`. | TASK-05a và TASK-05c. | Ca 1, 2, 3, 4, 5, 6, 11, 12, 14. |
| TASK-05d2 | Vòng đời: TTL (mặc định/tối thiểu 24 giờ, tối đa 7 ngày, fail-fast), thay key hết hạn trong transaction, job dọn dẹp `FOR UPDATE SKIP LOCKED`, CORS. | TASK-05d1. | Ca 8, 9, 10, 13. |
| TASK-05e | Regression và evidence. | TASK-05d2. | Chạy lại và ghi evidence cho toàn bộ 14 ca trong test plan. |
| TASK-05f | Cập nhật contract, OpenAPI và hướng dẫn frontend. | TASK-05d2. | Chạy sau 05d2; không được làm lệch contract đã duyệt trong ADR-003. |

Thứ tự: TASK-05a và TASK-05b độc lập; TASK-05c chờ duyệt báo cáo 05b; TASK-05d1 cần 05a và 05c; TASK-05d2 cần 05d1; TASK-05e và TASK-05f đều cần 05d2. Các ca 3, 8, 9 và 12 giữ yêu cầu PostgreSQL thật như test plan phía trên.

## Migration planning — chưa có SQL/migration

- Migration idempotency áp dụng theo database-per-tenant, không phải một database dùng chung. `TenantMigrationService.migrateTenant(TenantRegistryRecord)` tạo datasource riêng cho tenant và chạy Flyway trên các tenant migration locations đã cấu hình (`src/main/java/com/company/logicstic/service/TenantMigrationService.java:55-66`). Thực thi sau này phải theo từng tenant qua `TenantMigrationService`, sau khi có phê duyệt; evidence này không cho phép chạy migration.
- Version sẽ được chốt ở TASK-05b bằng cách kiểm lại source migration head tại thời điểm soạn SQL, đối chiếu baseline v53 và Flyway history runtime; báo cáo kết quả đối chiếu trước khi soạn SQL. Snapshot read-only ngày 2026-11-07: baseline v53; tenant migration source hiện có V54–V56 (head V56); `us_logisticsx` có latest successful Flyway V53. Do đó V54 hiện là migration kế tiếp đang chờ trên runtime này; V57 chỉ là ứng viên cho migration mới sau source head V56 nếu source head và kế hoạch nâng runtime không đổi. Chưa chốt version chính thức.
- Lệnh kiểm tra runtime chỉ đọc Flyway history, giới hạn 5 dòng và kết thúc bằng `ROLLBACK`; không đọc business rows, không tạo/chạy SQL migration.
- Môi trường/phân loại runtime và owner/operator của `us_logisticsx` chưa được xác nhận; provenance/owner của target-only triggers/functions cũng chưa được xác nhận (`.codex-handoff/evidence/TASK-01.md:5,24,48-56`; `.codex-handoff/EXECUTION_PLAN.md:301-304`). Việc này không chặn TASK-05b nếu phạm vi chỉ là source/baseline/Flyway-history reconciliation read-only. Nó chặn migration execution hoặc test ghi dữ liệu vào `us_logisticsx` cho tới khi owner, runtime drift và quy trình được xác minh theo workflow.

## TASK-05b — Đối chiếu version migration (read-only, 2026-11-07)

- **Trạng thái 05b:** READY_FOR_REVIEW; approved=false. Đây là ghi nhận ở evidence vì workflow/backlog chỉ có TASK-01..TASK-28, không có task record cho 05b. **TASK-05 canonical vẫn IN_PROGRESS, approved=false** trong TASKS.json; không có trạng thái task nào khác được đổi.
- **Phạm vi:** đọc source, task documents và cấu hình; một truy vấn PostgreSQL chỉ đọc có BEGIN READ ONLY và ROLLBACK; không đọc business rows, không chạy Flyway, không chạy test, không sửa source hoặc migration. Chưa thực hiện công việc TASK-05c.

### Inventory migration tenant hiện tại

Đã liệt kê toàn bộ file trong src/main/resources/db/migration/tenant/. Có 56 migration versioned đang hoạt động, liên tục V1–V56; source head hiện tại là **V56**. Không có khoảng trống hoặc trùng version trong các file migration đang hoạt động.

- **Lệnh inventory:** rg --files src/main/resources/db/migration/tenant | sort. Bộ đếm version trên các file Vn__*.sql ở thư mục gốc xác nhận COUNT=56, HEAD=56, GAPS=[], DUPLICATES=[]. Có thêm hai file .sql.disabled trong obsolete/ như ghi dưới đây.

| Version | Tên file |
|---:|---|
| V1 | V1__baseline_business_schema.sql |
| V2 | V2__create_trip_driver_assignments.sql |
| V3 | V3__add_trip_mileage_breakdown.sql |
| V4 | V4__extend_trip_stops_execution.sql |
| V5 | V5__extend_expenses_attribution.sql |
| V6 | V6__create_load_events.sql |
| V7 | V7__create_calculation_snapshots.sql |
| V8 | V8__preserve_trip_driver_assignment_history.sql |
| V9 | V9__create_shipment_costs_and_accessorial_charges.sql |
| V10 | V10__create_driver_pay_and_settlement_tables.sql |
| V11 | V11__create_payroll_and_payslip_tables.sql |
| V12 | V12__normalize_legacy_audit_column_names.sql |
| V13 | V13__protect_settlement_financial_history.sql |
| V14 | V14__add_multi_jurisdiction_payroll_framework.sql |
| V15 | V15__protect_locked_payroll_history.sql |
| V16 | V16__preserve_immutable_payslip_artifacts.sql |
| V17 | V17__add_immutable_payroll_payment_attempts.sql |
| V18 | V18__journal_verified_payroll_payment_events.sql |
| V19 | V19__add_audited_manual_payroll_bank_reconciliation.sql |
| V20 | V20__complete_payroll_runs_and_zero_payment_disposition.sql |
| V21 | V21__create_versioned_customer_rate_policies.sql |
| V22 | V22__add_audited_load_pickup_business_date.sql |
| V23 | V23__add_immutable_contract_load_rating_mileage.sql |
| V24 | V24__create_immutable_accepted_rating_snapshots.sql |
| V25 | V25__create_immutable_invoice_tax_assessments.sql |
| V26 | V26__link_rated_primary_invoices_and_command_audit.sql |
| V27 | V27__enforce_signed_billing_chains_and_credit_caps.sql |
| V28 | V28__audit_settlement_billing_recalculations_and_adjustments.sql |
| V29 | V29__preserve_driver_settlement_calculation_history.sql |
| V30 | V30__create_immutable_optimization_policy_and_run_audit.sql |
| V31 | V31__allow_unscored_infeasible_optimization_candidates.sql |
| V32 | V32__capture_qualified_candidate_source_inputs.sql |
| V33 | V33__guard_atomic_optimization_acceptance.sql |
| V34 | V34__capture_immutable_fleet_history_and_mileage_attribution.sql |
| V35 | V35__guard_fleet_execution_context_and_capture_time.sql |
| V36 | V36__add_payment_financial_integrity_and_idempotency.sql |
| V37 | V37__add_optimistic_locking_to_core_entities.sql |
| V38 | V38__protect_payment_command_history.sql |
| V39 | V39__create_lark_user_mappings.sql |
| V40 | V40__drop_internal_chat_tables.sql |
| V41 | V41__create_lark_event_receipts.sql |
| V42 | V42__persist_lark_event_inbox.sql |
| V43 | V43__track_lark_base_sync.sql |
| V44 | V44__create_ai_gap_tables.sql |
| V45 | V45__extend_driver_licenses_and_document_expiry.sql |
| V46 | V46__create_driver_personal_profile_and_emergency_contacts.sql |
| V47 | V47__create_driver_contracts_and_insurances.sql |
| V48 | V48__create_driver_dependents_and_bank_accounts.sql |
| V49 | V49__create_driver_operational_status.sql |
| V50 | V50__create_driver_violations.sql |
| V51 | V51__add_ord_operational_fields.sql |
| V52 | V52__add_shipment_cost_void_audit.sql |
| V53 | V53__add_expense_rejection_audit.sql |
| V54 | V54__add_employee_type_to_employees.sql |
| V55 | V55__preserve_operational_and_financial_history.sql |
| V56 | V56__retain_load_event_reference_history.sql |

Hai file trong thư mục con obsolete/ là V8__create_shipment_costs.sql.disabled và V9__create_accessorial_charges.sql.disabled. Chúng có số tên trùng V8/V9 nhưng hậu tố .sql.disabled nên không phải migration SQL hoạt động được Flyway nhận diện; không tính là version trùng trong source chain. README.md cũng ghi V56 là head, nhưng mỗi tenant có lịch sử áp dụng riêng.

### Baseline và runtime history

- Baseline được duyệt là **V53**. Tài liệu xác lập: .codex-handoff/reference/BASELINE.md (PostgreSQL 16.15, schema-only dump ngày 2026-11-05) và .codex-handoff/reference/logistics_schema_v53_2026-11-05.txt; SHA-256 a37d13e0c074b01fc1e3599a57d958fee2831692d32efa1004dd10259bb69740. Hash khớp giá trị trong TASKS.json. TASK-01 đang DONE/approved=true cho read-only audit, không phải phê duyệt migration.
- Truy vấn được chạy với quyền chỉ đọc trên target us_logisticsx; transaction được kết thúc bằng ROLLBACK:

  ```bash
  docker exec -i logistics-postgres psql -X -v ON_ERROR_STOP=1 -U postgres -d us_logisticsx -c "BEGIN READ ONLY; SELECT current_database() AS database, current_setting('server_version') AS pg_version; SELECT version, success, installed_on FROM public.flyway_schema_history ORDER BY installed_rank DESC LIMIT 5; ROLLBACK;"
  ```

- **Kết quả thực tế:** PostgreSQL 16.15; các dòng mới nhất đều success=true: V53 (2026-11-03 07:56:23.05655), V52 (2026-11-03 07:56:22.975058), V51 (2026-11-03 07:56:22.891259), V50 (2026-11-03 07:56:22.784551), V49 (2026-11-03 07:56:22.676863). Query thành công và trả ROLLBACK; không có ghi dữ liệu hoặc chạy Flyway.
- Lịch sử Flyway của target kết thúc tại V53; V54–V56 hiện có trong source nhưng chưa được ghi nhận là đã áp dụng trên target này. History version bằng baseline V53 không chứng minh schema khớp baseline: TASK-01 ghi nhận target có trigger/function runtime-only và sai khác khác với schema snapshot (evidence/TASK-01.md:45-57). Môi trường (dev/staging/khác) và owner/operator của us_logisticsx vẫn chưa xác định; không phân loại target là dev.

### Task có thể ảnh hưởng version / nguy cơ trùng

- TASKS.json là nguồn trạng thái chuẩn. Nó ghi TASK-05 IN_PROGRESS/approved=false, TASK-26 TODO/approved=false và TASK-04 READY_FOR_REVIEW/approved=false. EXECUTION_PLAN.md có nội dung trạng thái cũ (TASK-05 BLOCKED, không có task IN_PROGRESS); dùng TASKS.json cho trạng thái hiện tại. Evidence TASK-26 hiện là NOT_STARTED, chưa có migration được đề xuất hoặc version được phân bổ.
- TASK-04 đã thêm V56__retain_load_event_reference_history.sql vào source; V56 đã được tính trong source head ở trên, không phải version kế tiếp. TASK-04 evidence còn trạng thái backlog READY_FOR_REVIEW/approved=false; báo cáo này không thay đổi trạng thái hay phê duyệt của TASK-04.
- TASK-02 (BLOCKED) có đề xuất DDL cho quan hệ Load–Trip/Stop nhưng không chỉ định migration version. TASK-08 (TODO) đề xuất resource_reservations nhưng chưa có version hoặc migration. TASK-28 (BLOCKED) bàn về migration safety và các V54–V56 đã có, không phân bổ version mới. Rà soát evidence của các task chưa DONE không tìm thấy task nào đang dành riêng V57.
- Vì vậy hiện không phát hiện **version collision đã được phân bổ**, nhưng không có sổ đăng ký version riêng và các task mở có thể được mở rộng. TASK-26 hiện không có migration trong contract/evidence, nhưng nếu TASK-26 hoặc task khác thêm migration trước 05c thì phải xử lý như xung đột tiềm tàng: phối hợp một luồng migration duy nhất, kiểm tra source/task records mới nhất, rồi chọn version kế tiếp liên tục sau source head; không đổi tên/reuse version đã phát hành và không bật out-of-order.

### Tenant migration và giới hạn cấu hình

- TenantMigrationService.migrateAllActiveTenants() lấy danh sách ACTIVE từ TenantRegistryService.findAllActiveTenants() rồi migrate tuần tự từng tenant (src/main/java/com/company/logicstic/service/TenantMigrationService.java:28-52; registry query ở TenantRegistryService.java:70-76). Mỗi tenant nhận một datasource riêng từ tenant registry; Flyway chạy các locations trong TenancyProperties.migration.locations, với baselineOnMigrate(false), validateOnMigrate(true), cleanDisabled(true) (TenantMigrationService.java:55-67). Lỗi ở một tenant dừng batch; các tenant đã migrate trước đó không được tự rollback.
- Khi TENANCY_ENABLED=true, TenantMigrationBootstrapConfiguration bỏ qua migration trên routing datasource và gọi batch ACTIVE tenants bằng ApplicationRunner nếu Flyway enabled (TenantMigrationBootstrapConfiguration.java:25-56). Cấu hình mặc định tại root application.yml là TENANCY_ENABLED=false, SPRING_FLYWAY_ENABLED=true, location classpath:db/migration/tenant; root docker-compose lại mặc định SPRING_FLYWAY_ENABLED=false nếu không override (application.yml:26-30,78-84; docker-compose.yml:49-50). Vì vậy cần xác nhận override/profile của deployment thực tế trước rollout.
- Không thể xác định danh sách tenant chỉ bằng cấu hình trong repo: cấu hình chỉ có thông tin kết nối control registry qua biến môi trường, còn danh sách được đọc động từ bảng tenant_registry theo status ACTIVE. Báo cáo này không truy vấn registry. Cần người có thẩm quyền cung cấp/duyệt tenant rollout scope và cho phép đọc Flyway history/schema từng tenant trước khi triển khai.
- Có source/config tree thứ hai dưới bin/; PROJECT_MAP.md ghi nguồn gốc và việc có còn được triển khai hay không chưa xác minh. bin/src/main/resources/application.yml có cấu hình migration legacy khác root config. Cần xác nhận deployment dùng root hay bin/ và effective env vars; không suy ra từ local Docker Compose.

### Kết luận version và gate cho TASK-05c

- **Đề xuất hiện tại: V57**, là version kế tiếp liên tục sau source head V56 trong snapshot 2026-11-07. Đây chỉ là ứng viên, chưa phải version chốt và chưa có SQL/migration.
- Riêng us_logisticsx, migration chưa áp dụng kế tiếp theo Flyway history là V54, không phải V57; khi có migration V57, Flyway sẽ còn phải áp dụng V54–V56 trên target này trước đó. Cần rà soát drift và có rollout được duyệt cho từng tenant; không áp dụng migration hoặc chạy test ghi dữ liệu trên target này.
- **Bắt buộc ngay trước khi soạn SQL ở TASK-05c:** kiểm tra lại toàn bộ source migration names/head, các migration/task additions kể từ báo cáo này (đặc biệt TASK-26), baseline được chấp nhận, và Flyway history của từng tenant trong rollout scope. Báo cáo lại kết quả nếu source head/version kế hoạch/runtime có thay đổi; không bắt đầu soạn SQL nếu còn collision hoặc scope chưa rõ. Chỉ sau khi người dùng duyệt báo cáo 05b mới tiếp tục 05c; nội dung SQL cũng cần được duyệt riêng trước khi tạo file migration.
- **Tests:** NOT_RUN — TASK-05b là đối chiếu chỉ đọc; người dùng yêu cầu không chạy test. **Build:** NOT_RUN — ngoài phạm vi read-only. Không có lệnh migration.
- **Chưa chắc chắn cần xác nhận:** tenant nào thuộc rollout; môi trường và owner/operator của us_logisticsx; effective deployment profile/env vars; root hay bin/ là artifact triển khai; runtime migration history/schema của các tenant còn lại; việc TASK-26 hoặc task mở khác có thay đổi kế hoạch DDL sau ngày đối chiếu.

### Human review of TASK-05b — 2026-11-07

Người dùng đã duyệt báo cáo TASK-05b trong evidence ngày 2026-11-07. Việc duyệt này chỉ chấp nhận kết quả đối chiếu và các điều kiện dưới đây; không phải phê duyệt SQL/migration hoặc cho phép áp dụng migration. Theo yêu cầu của người dùng, không thay đổi status hay approved của TASK-05, TASK-01, TASK-26 hoặc task nào khác. Trạng thái evidence-level của 05b vẫn READY_FOR_REVIEW, approved=false; TASK-05 trong TASKS.json vẫn IN_PROGRESS, approved=false.

Điều kiện được người dùng xác nhận:

1. Version migration idempotency **chưa chốt**; V57 vẫn chỉ là ứng viên. Ngay trước khi soạn SQL ở 05c phải kiểm tra source head, kế hoạch TASK-02/TASK-08 và Flyway history của từng tenant. Nếu version dự kiến bị trùng, chọn số tiếp theo còn trống sau source head thực tế.
2. Môi trường/owner của us_logisticsx, rollout scope, cấu hình deployment hiệu lực và artifact đang dùng (thư mục gốc hay bin/) **chưa xác nhận**. Các điểm này không chặn việc soạn SQL, nhưng chặn mọi thao tác áp dụng migration lên bất kỳ database thật nào cho đến khi người dùng xác nhận.
3. Áp dụng migration idempotency lên database có Flyway history ở V53 sẽ kéo theo V54–V56. TASK-01 chỉ cho phép audit; cần quyết định riêng của người dùng về V54–V56 trước khi migration idempotency chạy trên database đó.

### Trạng thái kế hoạch task con trong backlog

Kế hoạch tách TASK-05 thành 05a–05f **chưa được ghi vào TASKS.json**. Kế hoạch đã được áp dụng vào evidence TASK-05 ở mục “User-approved TASK-05 breakdown” (dòng 82 trở đi), nên đây không phải trường hợp prompt tách task bị bỏ qua.

WORKFLOW.md quy định TASKS.json là nguồn trạng thái chuẩn và chỉ một task được IN_PROGRESS; bản thân file WORKFLOW.md không có câu cấm task con một cách tường minh. Tuy nhiên validator hiện hành buộc đúng 28 ID TASK-01..TASK-28, đúng 28 task specs tương ứng, và không nhận diện task ID con. Thêm 05a–05f trực tiếp vào TASKS.json khi chưa cập nhật contract/schema/validator sẽ làm backlog validation thất bại. Vì vậy trạng thái và kế hoạch con vẫn được ghi ở evidence; TASKS.json và trạng thái task được giữ nguyên theo yêu cầu lượt này.

### Owner-directed task switch — 2026-11-07

After the historical notes above, the owner selected DB-V2 as the sole active execution scope, authorized isolated DEV setup, and selected cash-basis driver settlement. The canonical backlog now records TASK-05 as BLOCKED (prior work/evidence preserved) and TASK-29 as IN_PROGRESS with `execution_approved=true`; final `approved` remains false until human acceptance after review. The old statement that the validator accepts only 28 tasks and the earlier V57 candidate are historical: the validator now accepts TASK-01 through TASK-29, and tenant V57 is already occupied by AI dispatch concurrency/TTL. No migration or database reset was authorized against `us_logisticsx` by this task switch.
