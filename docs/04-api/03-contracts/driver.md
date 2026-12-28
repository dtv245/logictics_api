# Hợp đồng API DRIVER

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Hợp đồng API DRIVER |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

Schema dưới đây ghi tên DTO và Java signature được kiểm tra từ controller; JSON phải theo serialization/validation annotation trong DTO. Success envelope và lỗi dùng [01-conventions](../01-conventions.md).

| API | Request | Response | Validation/lỗi cần đọc | Bằng chứng |
|---|---|---|---|---|
| API-DRIVER-01 GET /api/driver-pay-policies | — | ResponseEntity<ApiResponse<List<DriverPayPolicyView>>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/payroll/DriverPayPolicyController.java :: DriverPayPolicyController.list` |
| API-DRIVER-02 POST /api/driver-pay-policies | DriverPayPolicyRequest | ResponseEntity<ApiResponse<DriverPayPolicyView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/payroll/DriverPayPolicyController.java :: DriverPayPolicyController.create` |
| API-DRIVER-03 GET /api/driver-pay-policies/{id} | — | ResponseEntity<ApiResponse<DriverPayPolicyView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/payroll/DriverPayPolicyController.java :: DriverPayPolicyController.get` |
| API-DRIVER-04 POST /api/driver-pay-policies/{id}/new-version | DriverPayPolicyRequest | ResponseEntity<ApiResponse<DriverPayPolicyView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/payroll/DriverPayPolicyController.java :: DriverPayPolicyController.newVersion` |
| API-DRIVER-15 GET /api/drivers | — | ResponseEntity<ApiResponse<PagedResponse<EmployeeView>>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverController.java :: DriverController.search` |
| API-DRIVER-16 POST /api/drivers | CreateEmployeeRequest | ResponseEntity<ApiResponse<EmployeeView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverController.java :: DriverController.create` |
| API-DRIVER-17 GET /api/drivers/expiring | — | ResponseEntity<ApiResponse<PagedResponse<DriverExpiringItemView>>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverProfileSummaryController.java :: DriverProfileSummaryController.expiring` |
| API-DRIVER-18 GET /api/drivers/{driverId}/accidents | — | ResponseEntity<ApiResponse<PagedResponse<DriverAccidentView>>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverAccidentController.java :: DriverAccidentController.list` |
| API-DRIVER-19 POST /api/drivers/{driverId}/accidents | CreateDriverAccidentRequest | ResponseEntity<ApiResponse<DriverAccidentView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverAccidentController.java :: DriverAccidentController.create` |
| API-DRIVER-20 DELETE /api/drivers/{driverId}/accidents/{accidentId} | — | ResponseEntity<Void> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverAccidentController.java :: DriverAccidentController.cancel` |
| API-DRIVER-21 GET /api/drivers/{driverId}/accidents/{accidentId} | — | ResponseEntity<ApiResponse<DriverAccidentView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverAccidentController.java :: DriverAccidentController.get` |
| API-DRIVER-22 PUT /api/drivers/{driverId}/accidents/{accidentId} | UpdateDriverAccidentRequest | ResponseEntity<ApiResponse<DriverAccidentView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverAccidentController.java :: DriverAccidentController.update` |
| API-DRIVER-23 GET /api/drivers/{driverId}/bank-accounts | — | ResponseEntity<ApiResponse<PagedResponse<DriverBankAccountView>>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverBankAccountController.java :: DriverBankAccountController.list` |
| API-DRIVER-24 POST /api/drivers/{driverId}/bank-accounts | CreateDriverBankAccountRequest | ResponseEntity<ApiResponse<DriverBankAccountView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverBankAccountController.java :: DriverBankAccountController.create` |
| API-DRIVER-25 DELETE /api/drivers/{driverId}/bank-accounts/{accountId} | — | ResponseEntity<Void> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverBankAccountController.java :: DriverBankAccountController.deactivate` |
| API-DRIVER-26 GET /api/drivers/{driverId}/bank-accounts/{accountId} | — | ResponseEntity<ApiResponse<DriverBankAccountView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverBankAccountController.java :: DriverBankAccountController.get` |
| API-DRIVER-27 PUT /api/drivers/{driverId}/bank-accounts/{accountId} | UpdateDriverBankAccountRequest | ResponseEntity<ApiResponse<DriverBankAccountView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverBankAccountController.java :: DriverBankAccountController.update` |
| API-DRIVER-28 GET /api/drivers/{driverId}/bank-accounts/{accountId}/sensitive | — | ResponseEntity<ApiResponse<DriverBankAccountSensitiveView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverBankAccountController.java :: DriverBankAccountController.getSensitive` |
| API-DRIVER-29 GET /api/drivers/{driverId}/certifications | — | ResponseEntity<ApiResponse<PagedResponse<DriverCertificationView>>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverCertificationController.java :: DriverCertificationController.list` |
| API-DRIVER-30 POST /api/drivers/{driverId}/certifications | CreateDriverCertificationRequest | ResponseEntity<ApiResponse<DriverCertificationView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverCertificationController.java :: DriverCertificationController.create` |
| API-DRIVER-31 DELETE /api/drivers/{driverId}/certifications/{certificationId} | — | ResponseEntity<Void> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverCertificationController.java :: DriverCertificationController.deactivate` |
| API-DRIVER-32 GET /api/drivers/{driverId}/certifications/{certificationId} | — | ResponseEntity<ApiResponse<DriverCertificationView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverCertificationController.java :: DriverCertificationController.get` |
| API-DRIVER-33 PUT /api/drivers/{driverId}/certifications/{certificationId} | UpdateDriverCertificationRequest | ResponseEntity<ApiResponse<DriverCertificationView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverCertificationController.java :: DriverCertificationController.update` |
| API-DRIVER-34 GET /api/drivers/{driverId}/contracts | — | ResponseEntity<ApiResponse<PagedResponse<EmploymentContractView>>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/EmploymentContractController.java :: EmploymentContractController.list` |
| API-DRIVER-35 POST /api/drivers/{driverId}/contracts | CreateEmploymentContractRequest | ResponseEntity<ApiResponse<EmploymentContractView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/EmploymentContractController.java :: EmploymentContractController.create` |
| API-DRIVER-36 DELETE /api/drivers/{driverId}/contracts/{contractId} | — | ResponseEntity<Void> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/EmploymentContractController.java :: EmploymentContractController.deactivate` |
| API-DRIVER-37 GET /api/drivers/{driverId}/contracts/{contractId} | — | ResponseEntity<ApiResponse<EmploymentContractView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/EmploymentContractController.java :: EmploymentContractController.get` |
| API-DRIVER-38 PUT /api/drivers/{driverId}/contracts/{contractId} | UpdateEmploymentContractRequest | ResponseEntity<ApiResponse<EmploymentContractView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/EmploymentContractController.java :: EmploymentContractController.update` |
| API-DRIVER-39 GET /api/drivers/{driverId}/dependents | — | ResponseEntity<ApiResponse<PagedResponse<DriverDependentView>>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverDependentController.java :: DriverDependentController.list` |
| API-DRIVER-40 POST /api/drivers/{driverId}/dependents | CreateDriverDependentRequest | ResponseEntity<ApiResponse<DriverDependentView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverDependentController.java :: DriverDependentController.create` |
| API-DRIVER-41 DELETE /api/drivers/{driverId}/dependents/{dependentId} | — | ResponseEntity<Void> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverDependentController.java :: DriverDependentController.deactivate` |
| API-DRIVER-42 GET /api/drivers/{driverId}/dependents/{dependentId} | — | ResponseEntity<ApiResponse<DriverDependentView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverDependentController.java :: DriverDependentController.get` |
| API-DRIVER-43 PUT /api/drivers/{driverId}/dependents/{dependentId} | UpdateDriverDependentRequest | ResponseEntity<ApiResponse<DriverDependentView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverDependentController.java :: DriverDependentController.update` |
| API-DRIVER-44 GET /api/drivers/{driverId}/dependents/{dependentId}/sensitive | — | ResponseEntity<ApiResponse<DriverDependentSensitiveView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverDependentController.java :: DriverDependentController.getSensitive` |
| API-DRIVER-45 GET /api/drivers/{driverId}/emergency-contacts | — | ResponseEntity<ApiResponse<PagedResponse<DriverEmergencyContactView>>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverEmergencyContactController.java :: DriverEmergencyContactController.list` |
| API-DRIVER-46 POST /api/drivers/{driverId}/emergency-contacts | CreateDriverEmergencyContactRequest | ResponseEntity<ApiResponse<DriverEmergencyContactView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverEmergencyContactController.java :: DriverEmergencyContactController.create` |
| API-DRIVER-47 DELETE /api/drivers/{driverId}/emergency-contacts/{contactId} | — | ResponseEntity<Void> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverEmergencyContactController.java :: DriverEmergencyContactController.deactivate` |
| API-DRIVER-48 GET /api/drivers/{driverId}/emergency-contacts/{contactId} | — | ResponseEntity<ApiResponse<DriverEmergencyContactView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverEmergencyContactController.java :: DriverEmergencyContactController.get` |
| API-DRIVER-49 PUT /api/drivers/{driverId}/emergency-contacts/{contactId} | UpdateDriverEmergencyContactRequest | ResponseEntity<ApiResponse<DriverEmergencyContactView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverEmergencyContactController.java :: DriverEmergencyContactController.update` |
| API-DRIVER-50 GET /api/drivers/{driverId}/health-checks | — | ResponseEntity<ApiResponse<PagedResponse<DriverHealthCheckView>>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverHealthCheckController.java :: DriverHealthCheckController.list` |
| API-DRIVER-51 POST /api/drivers/{driverId}/health-checks | CreateDriverHealthCheckRequest | ResponseEntity<ApiResponse<DriverHealthCheckView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverHealthCheckController.java :: DriverHealthCheckController.create` |
| API-DRIVER-52 DELETE /api/drivers/{driverId}/health-checks/{checkId} | — | ResponseEntity<Void> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverHealthCheckController.java :: DriverHealthCheckController.deactivate` |
| API-DRIVER-53 GET /api/drivers/{driverId}/health-checks/{checkId} | — | ResponseEntity<ApiResponse<DriverHealthCheckView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverHealthCheckController.java :: DriverHealthCheckController.get` |
| API-DRIVER-54 PUT /api/drivers/{driverId}/health-checks/{checkId} | UpdateDriverHealthCheckRequest | ResponseEntity<ApiResponse<DriverHealthCheckView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverHealthCheckController.java :: DriverHealthCheckController.update` |
| API-DRIVER-55 GET /api/drivers/{driverId}/insurances | — | ResponseEntity<ApiResponse<PagedResponse<DriverInsuranceView>>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverInsuranceController.java :: DriverInsuranceController.list` |
| API-DRIVER-56 POST /api/drivers/{driverId}/insurances | CreateDriverInsuranceRequest | ResponseEntity<ApiResponse<DriverInsuranceView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverInsuranceController.java :: DriverInsuranceController.create` |
| API-DRIVER-57 DELETE /api/drivers/{driverId}/insurances/{insuranceId} | — | ResponseEntity<Void> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverInsuranceController.java :: DriverInsuranceController.deactivate` |
| API-DRIVER-58 GET /api/drivers/{driverId}/insurances/{insuranceId} | — | ResponseEntity<ApiResponse<DriverInsuranceView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverInsuranceController.java :: DriverInsuranceController.get` |
| API-DRIVER-59 PUT /api/drivers/{driverId}/insurances/{insuranceId} | UpdateDriverInsuranceRequest | ResponseEntity<ApiResponse<DriverInsuranceView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverInsuranceController.java :: DriverInsuranceController.update` |
| API-DRIVER-60 GET /api/drivers/{driverId}/insurances/{insuranceId}/sensitive | — | ResponseEntity<ApiResponse<DriverInsuranceSensitiveView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverInsuranceController.java :: DriverInsuranceController.getSensitive` |
| API-DRIVER-61 GET /api/drivers/{driverId}/licenses | — | ResponseEntity<ApiResponse<PagedResponse<DriverLicenseView>>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverLicenseController.java :: DriverLicenseController.list` |
| API-DRIVER-62 POST /api/drivers/{driverId}/licenses | CreateDriverLicenseRequest | ResponseEntity<ApiResponse<DriverLicenseView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverLicenseController.java :: DriverLicenseController.create` |
| API-DRIVER-63 DELETE /api/drivers/{driverId}/licenses/{licenseId} | — | ResponseEntity<Void> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverLicenseController.java :: DriverLicenseController.deactivate` |
| API-DRIVER-64 GET /api/drivers/{driverId}/licenses/{licenseId} | — | ResponseEntity<ApiResponse<DriverLicenseView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverLicenseController.java :: DriverLicenseController.get` |
| API-DRIVER-65 PUT /api/drivers/{driverId}/licenses/{licenseId} | UpdateDriverLicenseRequest | ResponseEntity<ApiResponse<DriverLicenseView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverLicenseController.java :: DriverLicenseController.update` |
| API-DRIVER-66 GET /api/drivers/{driverId}/licenses/{licenseId}/sensitive | — | ResponseEntity<ApiResponse<DriverLicenseSensitiveView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverLicenseController.java :: DriverLicenseController.getSensitive` |
| API-DRIVER-67 GET /api/drivers/{driverId}/operational-status | — | ResponseEntity<ApiResponse<DriverOperationalStatusView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverOperationalStatusController.java :: DriverOperationalStatusController.get` |
| API-DRIVER-68 PUT /api/drivers/{driverId}/operational-status | UpdateDriverOperationalStatusRequest | ResponseEntity<ApiResponse<DriverOperationalStatusView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverOperationalStatusController.java :: DriverOperationalStatusController.update` |
| API-DRIVER-69 GET /api/drivers/{driverId}/profile | — | ResponseEntity<ApiResponse<DriverProfileView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverProfileController.java :: DriverProfileController.get` |
| API-DRIVER-70 PUT /api/drivers/{driverId}/profile | UpsertDriverProfileRequest | ResponseEntity<ApiResponse<DriverProfileView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverProfileController.java :: DriverProfileController.upsert` |
| API-DRIVER-71 GET /api/drivers/{driverId}/profile-summary | — | ResponseEntity<ApiResponse<DriverProfileSummaryView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverProfileSummaryController.java :: DriverProfileSummaryController.summary` |
| API-DRIVER-72 GET /api/drivers/{driverId}/profile/sensitive | — | ResponseEntity<ApiResponse<DriverProfileSensitiveView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverProfileController.java :: DriverProfileController.getSensitive` |
| API-DRIVER-73 GET /api/drivers/{driverId}/violations | — | ResponseEntity<ApiResponse<PagedResponse<DriverViolationView>>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverViolationController.java :: DriverViolationController.list` |
| API-DRIVER-74 POST /api/drivers/{driverId}/violations | CreateDriverViolationRequest | ResponseEntity<ApiResponse<DriverViolationView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverViolationController.java :: DriverViolationController.create` |
| API-DRIVER-75 DELETE /api/drivers/{driverId}/violations/{violationId} | — | ResponseEntity<Void> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverViolationController.java :: DriverViolationController.deactivate` |
| API-DRIVER-76 GET /api/drivers/{driverId}/violations/{violationId} | — | ResponseEntity<ApiResponse<DriverViolationView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverViolationController.java :: DriverViolationController.get` |
| API-DRIVER-77 PUT /api/drivers/{driverId}/violations/{violationId} | UpdateDriverViolationRequest | ResponseEntity<ApiResponse<DriverViolationView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverViolationController.java :: DriverViolationController.update` |
| API-DRIVER-78 DELETE /api/drivers/{id} | — | ResponseEntity<ApiResponse<Void>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverController.java :: DriverController.delete` |
| API-DRIVER-79 GET /api/drivers/{id} | — | ResponseEntity<ApiResponse<EmployeeView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverController.java :: DriverController.getById` |
| API-DRIVER-80 PUT /api/drivers/{id} | CreateEmployeeRequest | ResponseEntity<ApiResponse<EmployeeView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/driver/DriverController.java :: DriverController.update` |
| API-DRIVER-81 GET /api/reports/drivers/ranking | Query `from`, `to`, `currency`, `sortBy`, `limit` (đều tùy chọn) | ResponseEntity<ApiResponse<DriverRankingReport>> | Driver chưa giao đơn nào trong kỳ: `score`, `onTimePercent` = null, `scoreMetric.reason` = `INSUFFICIENT_DATA`, xếp cuối | `src/main/java/com/company/logicstic/controller/report/ReportController.java :: ReportController.getDriverRanking` |

## Request fields từ DTO

### CreateDriverAccidentRequest

`src/main/java/com/company/logicstic/dto/driverprofile/CreateDriverAccidentRequest.java :: CreateDriverAccidentRequest`

```java
@NotNull UUID truckId,
UUID tripId,
@NotBlank @Size(max = 100) String accidentType,
@NotBlank @Size(max = 50) String severity,
@NotNull OffsetDateTime accidentDateTime,
@NotNull @DecimalMin("-90.0") @DecimalMax("90.0") Double latitude,
@NotNull @DecimalMin("-180.0") @DecimalMax("180.0") Double longitude,
@Size(max = 500) String address,
@Size(max = 4000) String description,
@Size(max = 200) String weatherConditions,
@Size(max = 200) String roadConditions,
@NotNull Boolean anyInjuries,
@Min(0) Integer numberOfInjuries,
@Size(max = 2000) String injuryDescription,
@NotNull Boolean vehicleDamaged,
@Size(max = 2000) String vehicleDamageDescription,
@DecimalMin("0.00") @Digits(integer = 16, fraction = 2) BigDecimal estimatedDamageCost,
@NotNull Boolean vehicleDrivable,
@NotNull Boolean policeReportFiled,
@Size(max = 100) String policeReportNumber,
@NotNull Boolean insuranceNotified,
OffsetDateTime insuranceNotifiedAt,
@Size(max = 100) String insuranceClaimNumber,
@Pattern(regexp = "REPORTED|UNDER_REVIEW|RESOLVED|CLOSED|CANCELLED") String status,
UUID documentId
```

### CreateDriverBankAccountRequest

`src/main/java/com/company/logicstic/dto/driverprofile/CreateDriverBankAccountRequest.java :: CreateDriverBankAccountRequest`

```java
@NotBlank @Size(max = 128) String bankName,
@NotBlank @Pattern(regexp = "[A-Za-z0-9 -]{8,34}|\\*{4}[A-Za-z0-9]{4}") String accountNumber,
@NotBlank @Size(max = 255) String accountHolderName,
@NotNull Boolean primary
```

### CreateDriverCertificationRequest

`src/main/java/com/company/logicstic/dto/driverlicense/CreateDriverCertificationRequest.java :: CreateDriverCertificationRequest`

```java
@NotBlank @Pattern(regexp = "TRANSPORT_OPERATIONS|SAFETY|DANGEROUS_GOODS|OTHER") String type,
@NotBlank @Size(max = 255) String name,
@NotNull @PastOrPresent LocalDate issuedDate,
LocalDate expiryDate,
@Size(max = 255) String issuer,
UUID documentId
```

### CreateDriverDependentRequest

`src/main/java/com/company/logicstic/dto/driverprofile/CreateDriverDependentRequest.java :: CreateDriverDependentRequest`

```java
@NotBlank @Size(max = 255) String fullName,
@NotBlank @Size(max = 64) String relationship,
@PastOrPresent LocalDate dateOfBirth,
@Pattern(regexp = "[0-9]{9}|[0-9]{12}|\\*{4}[0-9]{4}") String nationalIdNumber,
@Pattern(regexp = "[0-9]{10}|[0-9]{13}|\\*{4}[0-9]{4}") String taxCode,
LocalDate deductionStartDate,
LocalDate deductionEndDate
```

### CreateDriverEmergencyContactRequest

`src/main/java/com/company/logicstic/dto/driverprofile/CreateDriverEmergencyContactRequest.java :: CreateDriverEmergencyContactRequest`

```java
@NotBlank @Size(max = 255) String fullName,
@NotBlank @Size(max = 64) String relationship,
@NotBlank @Pattern(regexp = "\\+?[0-9().\\-\\s]{8,24}") String phoneNumber,
@Size(max = 1000) String address,
@NotNull Boolean primary
```

### CreateDriverHealthCheckRequest

`src/main/java/com/company/logicstic/dto/driverlicense/CreateDriverHealthCheckRequest.java :: CreateDriverHealthCheckRequest`

```java
@NotNull @PastOrPresent LocalDate checkedDate,
@NotNull LocalDate expiryDate,
@NotBlank @Size(max = 255) String facility,
@NotBlank @Pattern(regexp = "FIT|UNFIT") String conclusion,
UUID documentId
```

### CreateDriverInsuranceRequest

`src/main/java/com/company/logicstic/dto/driverprofile/CreateDriverInsuranceRequest.java :: CreateDriverInsuranceRequest`

```java
@Pattern(regexp = "[A-Za-z0-9 -]{8,20}|\\*{4}[A-Za-z0-9]{4}") String socialInsuranceNumber,
@Pattern(regexp = "[A-Za-z0-9 -]{8,20}|\\*{4}[A-Za-z0-9]{4}") String healthInsuranceCardNumber,
@Size(max = 255) String registeredClinic,
@NotNull LocalDate participationStartDate,
LocalDate participationEndDate,
@Size(max = 32) String socialInsuranceStatus,
@Size(max = 32) String healthInsuranceStatus,
@Size(max = 32) String unemploymentInsuranceStatus,
@DecimalMin("0.00") @Digits(integer = 16, fraction = 2) BigDecimal insuredSalary,
LocalDate healthInsuranceExpiryDate,
@Size(max = 1000) String note
```

### CreateDriverLicenseRequest

`src/main/java/com/company/logicstic/dto/driverlicense/CreateDriverLicenseRequest.java :: CreateDriverLicenseRequest`

```java
@NotBlank @Size(max = 64) String licenseNumber,
@NotBlank @Size(max = 64) String licenseClass,
@Size(max = 1000) String endorsements,
@NotBlank @Pattern(regexp = "[A-Za-z]{2}") String issuingCountry,
@Size(max = 64) String issuingRegion,
@NotNull @PastOrPresent OffsetDateTime issuedDate,
@NotNull OffsetDateTime expiryDate,
@Size(max = 255) String issuedPlace,
@Min(0) @Max(12) Integer remainingPoints,
OffsetDateTime medicalCertificateExpiryDate,
UUID documentId,
UUID frontImageDocumentId,
UUID backImageDocumentId
```

### CreateDriverViolationRequest

`src/main/java/com/company/logicstic/dto/driverprofile/CreateDriverViolationRequest.java :: CreateDriverViolationRequest`

```java
@NotNull OffsetDateTime violationDate,
@NotBlank @Size(max = 100) String violationType,
@NotBlank @Size(max = 4000) String description,
@DecimalMin("0.00") @Digits(integer = 16, fraction = 2) BigDecimal fineAmount,
@Pattern(regexp = "[A-Za-z]{3}") String fineCurrency,
UUID tripId,
UUID documentId,
@Pattern(regexp = "OPEN|UNDER_REVIEW|RESOLVED|DISPUTED|CANCELLED") String resolutionStatus
```

### CreateEmployeeRequest

`src/main/java/com/company/logicstic/dto/employee/CreateEmployeeRequest.java :: CreateEmployeeRequest`

```java
@NotBlank @Email String email,
@NotBlank String firstName,
@NotBlank String lastName,
String phoneNumber,
@NotBlank String salaryType,
@NotBlank String status,
@NotNull OffsetDateTime joinedDate,
UUID roleId,
@NotNull BigDecimal salaryAmount,
@NotBlank String salaryCurrency,
String addressLine1,
String addressLine2,
String addressCity,
String addressState,
String addressZipCode,
String addressCountry
```

### CreateEmploymentContractRequest

`src/main/java/com/company/logicstic/dto/driverprofile/CreateEmploymentContractRequest.java :: CreateEmploymentContractRequest`

```java
@NotBlank @Size(max = 100) String contractNumber,
@NotBlank @Pattern(regexp = "PROBATION|FIXED_TERM|INDEFINITE") String contractType,
@NotNull LocalDate signedDate,
@NotNull LocalDate effectiveDate,
LocalDate expiryDate,
UUID documentId,
LocalDate terminationDate,
@Size(max = 1000) String terminationReason
```

### DriverPayPolicyRequest

`src/main/java/com/company/logicstic/dto/payroll/DriverPayPolicyRequest.java :: DriverPayPolicyRequest`

```java
@NotBlank @Size(max = 80) String policyCode,
@NotBlank @Size(max = 200) String name,
UUID driverId,
@NotBlank @Pattern(regexp = "PER_MILE|PER_LOAD|PERCENT_REVENUE|HOURLY|DAILY|FLAT_RATE") String payMethod,
@PositiveOrZero @Digits(integer = 13, fraction = 6) BigDecimal perMileRate,
@PositiveOrZero @Digits(integer = 15, fraction = 4) BigDecimal perLoadRate,
@PositiveOrZero @Digits(integer = 13, fraction = 6) BigDecimal hourlyRate,
@PositiveOrZero @Digits(integer = 15, fraction = 4) BigDecimal dailyRate,
@PositiveOrZero @Digits(integer = 15, fraction = 4) BigDecimal flatRate,
@DecimalMin("0.0") @DecimalMax("1.0") @Digits(integer = 3, fraction = 6) BigDecimal revenuePercentage,
@Size(max = 40) String mileageBasis,
@Size(max = 50) String revenueBasis,
@PositiveOrZero @Digits(integer = 13, fraction = 6) BigDecimal detentionRate,
@PositiveOrZero Integer detentionFreeMinutes,
@Positive Integer detentionBlockMinutes,
@PositiveOrZero @Digits(integer = 15, fraction = 4) BigDecimal layoverRate,
@PositiveOrZero @Digits(integer = 15, fraction = 4) BigDecimal stopPayRate,
@NotBlank @Pattern(regexp = "[A-Z]{3}") String currency,
@NotNull LocalDate effectiveFrom,
LocalDate effectiveTo
```

### UpdateDriverAccidentRequest

`src/main/java/com/company/logicstic/dto/driverprofile/UpdateDriverAccidentRequest.java :: UpdateDriverAccidentRequest`

```java
@NotNull UUID truckId,
UUID tripId,
@NotBlank @Size(max = 100) String accidentType,
@NotBlank @Size(max = 50) String severity,
@NotNull OffsetDateTime accidentDateTime,
@NotNull @DecimalMin("-90.0") @DecimalMax("90.0") Double latitude,
@NotNull @DecimalMin("-180.0") @DecimalMax("180.0") Double longitude,
@Size(max = 500) String address,
@Size(max = 4000) String description,
@Size(max = 200) String weatherConditions,
@Size(max = 200) String roadConditions,
@NotNull Boolean anyInjuries,
@Min(0) Integer numberOfInjuries,
@Size(max = 2000) String injuryDescription,
@NotNull Boolean vehicleDamaged,
@Size(max = 2000) String vehicleDamageDescription,
@DecimalMin("0.00") @Digits(integer = 16, fraction = 2) BigDecimal estimatedDamageCost,
@NotNull Boolean vehicleDrivable,
@NotNull Boolean policeReportFiled,
@Size(max = 100) String policeReportNumber,
@NotNull Boolean insuranceNotified,
OffsetDateTime insuranceNotifiedAt,
@Size(max = 100) String insuranceClaimNumber,
@NotBlank @Pattern(regexp = "REPORTED|UNDER_REVIEW|RESOLVED|CLOSED|CANCELLED") String status,
UUID documentId
```

### UpdateDriverBankAccountRequest

`src/main/java/com/company/logicstic/dto/driverprofile/UpdateDriverBankAccountRequest.java :: UpdateDriverBankAccountRequest`

```java
@NotBlank @Size(max = 128) String bankName,
@NotBlank @Pattern(regexp = "[A-Za-z0-9 -]{8,34}|\\*{4}[A-Za-z0-9]{4}") String accountNumber,
@NotBlank @Size(max = 255) String accountHolderName,
@NotNull Boolean primary,
@NotNull Boolean active
```

### UpdateDriverCertificationRequest

`src/main/java/com/company/logicstic/dto/driverlicense/UpdateDriverCertificationRequest.java :: UpdateDriverCertificationRequest`

```java
@NotBlank @Pattern(regexp = "TRANSPORT_OPERATIONS|SAFETY|DANGEROUS_GOODS|OTHER") String type,
@NotBlank @Size(max = 255) String name,
@NotNull @PastOrPresent LocalDate issuedDate,
LocalDate expiryDate,
@Size(max = 255) String issuer,
UUID documentId,
@NotNull Boolean active
```

### UpdateDriverDependentRequest

`src/main/java/com/company/logicstic/dto/driverprofile/UpdateDriverDependentRequest.java :: UpdateDriverDependentRequest`

```java
@NotBlank @Size(max = 255) String fullName,
@NotBlank @Size(max = 64) String relationship,
@PastOrPresent LocalDate dateOfBirth,
@Pattern(regexp = "[0-9]{9}|[0-9]{12}|\\*{4}[0-9]{4}") String nationalIdNumber,
@Pattern(regexp = "[0-9]{10}|[0-9]{13}|\\*{4}[0-9]{4}") String taxCode,
LocalDate deductionStartDate,
LocalDate deductionEndDate,
@NotNull Boolean active
```

### UpdateDriverEmergencyContactRequest

`src/main/java/com/company/logicstic/dto/driverprofile/UpdateDriverEmergencyContactRequest.java :: UpdateDriverEmergencyContactRequest`

```java
@NotBlank @Size(max = 255) String fullName,
@NotBlank @Size(max = 64) String relationship,
@NotBlank @Pattern(regexp = "\\+?[0-9().\\-\\s]{8,24}") String phoneNumber,
@Size(max = 1000) String address,
@NotNull Boolean primary,
@NotNull Boolean active
```

### UpdateDriverHealthCheckRequest

`src/main/java/com/company/logicstic/dto/driverlicense/UpdateDriverHealthCheckRequest.java :: UpdateDriverHealthCheckRequest`

```java
@NotNull @PastOrPresent LocalDate checkedDate,
@NotNull LocalDate expiryDate,
@NotBlank @Size(max = 255) String facility,
@NotBlank @Pattern(regexp = "FIT|UNFIT") String conclusion,
UUID documentId,
@NotNull Boolean active
```

### UpdateDriverInsuranceRequest

`src/main/java/com/company/logicstic/dto/driverprofile/UpdateDriverInsuranceRequest.java :: UpdateDriverInsuranceRequest`

```java
@Pattern(regexp = "[A-Za-z0-9 -]{8,20}|\\*{4}[A-Za-z0-9]{4}") String socialInsuranceNumber,
@Pattern(regexp = "[A-Za-z0-9 -]{8,20}|\\*{4}[A-Za-z0-9]{4}") String healthInsuranceCardNumber,
@Size(max = 255) String registeredClinic,
@NotNull LocalDate participationStartDate,
LocalDate participationEndDate,
@Size(max = 32) String socialInsuranceStatus,
@Size(max = 32) String healthInsuranceStatus,
@Size(max = 32) String unemploymentInsuranceStatus,
@DecimalMin("0.00") @Digits(integer = 16, fraction = 2) BigDecimal insuredSalary,
LocalDate healthInsuranceExpiryDate,
@Size(max = 1000) String note,
@NotNull Boolean active
```

### UpdateDriverLicenseRequest

`src/main/java/com/company/logicstic/dto/driverlicense/UpdateDriverLicenseRequest.java :: UpdateDriverLicenseRequest`

```java
@Size(max = 64) String licenseNumber,
@NotBlank @Size(max = 64) String licenseClass,
@Size(max = 1000) String endorsements,
@NotBlank @Pattern(regexp = "[A-Za-z]{2}") String issuingCountry,
@Size(max = 64) String issuingRegion,
@NotNull @PastOrPresent OffsetDateTime issuedDate,
@NotNull OffsetDateTime expiryDate,
@Size(max = 255) String issuedPlace,
@Min(0) @Max(12) Integer remainingPoints,
OffsetDateTime medicalCertificateExpiryDate,
UUID documentId,
UUID frontImageDocumentId,
UUID backImageDocumentId,
@NotNull Boolean active
```

### UpdateDriverOperationalStatusRequest

`src/main/java/com/company/logicstic/dto/driverprofile/UpdateDriverOperationalStatusRequest.java :: UpdateDriverOperationalStatusRequest`

```java
@NotBlank @Pattern(regexp = "(?i)AVAILABLE|ON_TRIP|OFF_DUTY|ON_LEAVE|SUSPENDED") String availability,
UUID defaultVehicleId,
@DecimalMin("-90.0") @DecimalMax("90.0") @Digits(integer = 3, fraction = 7) BigDecimal lastKnownLatitude,
@DecimalMin("-180.0") @DecimalMax("180.0") @Digits(integer = 3, fraction = 7) BigDecimal lastKnownLongitude,
OffsetDateTime lastKnownAt,
@DecimalMin("0.0") @Digits(integer = 4, fraction = 2) BigDecimal leaveBalanceDays
```

### UpdateDriverViolationRequest

`src/main/java/com/company/logicstic/dto/driverprofile/UpdateDriverViolationRequest.java :: UpdateDriverViolationRequest`

```java
@NotNull OffsetDateTime violationDate,
@NotBlank @Size(max = 100) String violationType,
@NotBlank @Size(max = 4000) String description,
@DecimalMin("0.00") @Digits(integer = 16, fraction = 2) BigDecimal fineAmount,
@Pattern(regexp = "[A-Za-z]{3}") String fineCurrency,
UUID tripId,
UUID documentId,
@NotBlank @Pattern(regexp = "OPEN|UNDER_REVIEW|RESOLVED|DISPUTED|CANCELLED") String resolutionStatus,
@NotNull Boolean active
```

### UpdateEmploymentContractRequest

`src/main/java/com/company/logicstic/dto/driverprofile/UpdateEmploymentContractRequest.java :: UpdateEmploymentContractRequest`

```java
@NotBlank @Size(max = 100) String contractNumber,
@NotBlank @Pattern(regexp = "PROBATION|FIXED_TERM|INDEFINITE") String contractType,
@NotNull LocalDate signedDate,
@NotNull LocalDate effectiveDate,
LocalDate expiryDate,
UUID documentId,
LocalDate terminationDate,
@Size(max = 1000) String terminationReason,
@NotNull Boolean active
```

### UpsertDriverProfileRequest

`src/main/java/com/company/logicstic/dto/driverprofile/UpsertDriverProfileRequest.java :: UpsertDriverProfileRequest`

```java
@PastOrPresent LocalDate dateOfBirth,
@Pattern(regexp = "MALE|FEMALE|OTHER|UNSPECIFIED") String gender,
@Size(max = 80) String nationality,
@Pattern(regexp = "SINGLE|MARRIED|DIVORCED|WIDOWED|OTHER") String maritalStatus,
@Size(max = 80) String educationLevel,
@Pattern(regexp = "[0-9]{9}|[0-9]{12}|\\*{4}[0-9]{4}") String nationalIdNumber,
@PastOrPresent LocalDate nationalIdIssuedDate,
@Size(max = 255) String nationalIdIssuedPlace,
@Pattern(regexp = "[0-9]{10}|[0-9]{13}|\\*{4}[0-9]{4}") String personalTaxCode,
@Size(max = 2048) String avatarUrl,
@Size(max = 1000) String permanentAddress,
@Size(max = 1000) String temporaryAddress,
@Size(max = 255) String hometown
```

## JSON shape

```json
{"success":true,"code":"OK","message":"Request completed successfully","data":{},"errors":[],"meta":{}}
```

Đây là shape minh họa của ApiResponse, không phải payload cụ thể của từng endpoint; field thực tế xem DTO nêu trên. `src/main/java/com/company/logicstic/dto/ApiResponse.java :: success`.

Các mục self-service liên quan Q-17: [private]. Chi tiết ở repo private.
