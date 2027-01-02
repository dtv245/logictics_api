# Hợp đồng API AI

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Hợp đồng API AI |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

Schema dưới đây ghi tên DTO và Java signature được kiểm tra từ controller; JSON phải theo serialization/validation annotation trong DTO. Success envelope và lỗi dùng [01-conventions](../01-conventions.md).

| API | Request | Response | Validation/lỗi cần đọc | Bằng chứng |
|---|---|---|---|---|
| API-AI-01 GET /api/ai/config | — | ResponseEntity<ApiResponse<AiDispatchDtos.ConfigView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/ai/dispatch/AiDispatchController.java :: AiDispatchController.getConfig` |
| API-AI-02 POST /api/ai/dispatch/decisions/{id}/approve | — | ResponseEntity<ApiResponse<AiDispatchDtos.Suggestion>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/ai/dispatch/AiDispatchController.java :: AiDispatchController.approveDecision` |
| API-AI-03 POST /api/ai/dispatch/decisions/{id}/reject | AiDispatchDtos.RejectRequest | ResponseEntity<ApiResponse<AiDispatchDtos.Suggestion>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/ai/dispatch/AiDispatchController.java :: AiDispatchController.rejectDecision` |
| API-AI-04 GET /api/ai/dispatch/pending | — | ResponseEntity<ApiResponse<List<AiDispatchDtos.Suggestion>>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/ai/dispatch/AiDispatchController.java :: AiDispatchController.getPending` |
| API-AI-05 POST /api/ai/dispatch/runs | AiDispatchDtos.RunRequest | ResponseEntity<ApiResponse<AiDispatchDtos.RunResult>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/ai/dispatch/AiDispatchController.java :: AiDispatchController.runDispatch` |
| API-AI-06 GET /api/ai/dispatch/sessions | — | ResponseEntity<ApiResponse<PagedResponse<AiDispatchSession>>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/ai/dispatch/AiDispatchController.java :: AiDispatchController.listSessions` |
| API-AI-07 GET /api/ai/dispatch/sessions/{id} | — | ResponseEntity<ApiResponse<AiDispatchDtos.SessionDetail>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/ai/dispatch/AiDispatchController.java :: AiDispatchController.getSession` |
| API-AI-08 POST /api/ai/dispatch/sessions/{id}/cancel | — | ResponseEntity<ApiResponse<Map<String, String>>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/ai/dispatch/AiDispatchController.java :: AiDispatchController.cancelSession` |
| API-AI-09 GET /api/ai/features | — | ResponseEntity<ApiResponse<AiDispatchDtos.FeaturesView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/ai/dispatch/AiDispatchController.java :: AiDispatchController.getFeatures` |
| API-AI-10 GET /api/ai/gaps | — | ResponseEntity<ApiResponse<AiGapView.Summary>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/ai/gap/AiGapController.java :: AiGapController.getGaps` |
| API-AI-11 POST /api/ai/gaps/check | AiGapRequests.CheckRequest | ResponseEntity<ApiResponse<AiGapRequests.CheckResult>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/ai/gap/AiGapController.java :: AiGapController.checkGaps` |
| API-AI-12 POST /api/ai/gaps/{id}/answer | AiGapRequests.AnswerRequest | ResponseEntity<ApiResponse<AiGapView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/ai/gap/AiGapController.java :: AiGapController.answerGap` |
| API-AI-13 POST /api/ai/gaps/{id}/dismiss | AiGapRequests.DismissRequest | ResponseEntity<ApiResponse<AiGapView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/ai/gap/AiGapController.java :: AiGapController.dismissGap` |
| API-AI-14 POST /api/ai/loads/overview | AiDispatchDtos.OverviewRequest | ResponseEntity<ApiResponse<List<AiDispatchDtos.LoadStatusView>>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/ai/dispatch/AiDispatchController.java :: AiDispatchController.getOverview` |
| API-AI-15 POST /api/ai/loads/{loadId}/rerun | AiDispatchDtos.RerunRequest | ResponseEntity<ApiResponse<AiDispatchDtos.RerunResult>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/ai/dispatch/AiDispatchController.java :: AiDispatchController.rerun` |
| API-AI-16 GET /api/ai/loads/{loadId}/status | — | ResponseEntity<ApiResponse<AiDispatchDtos.LoadStatusView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/ai/dispatch/AiDispatchController.java :: AiDispatchController.getLoadStatus` |
| API-AI-17 GET /api/ai/runs | — | ResponseEntity<ApiResponse<PagedResponse<AiDispatchDtos.RunAuditView>>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/ai/dispatch/AiDispatchController.java :: AiDispatchController.getRuns` |
| API-AI-18 GET /api/ai/provider | — | ResponseEntity<ApiResponse<AiProviderDtos.SettingsView>> | Khóa API không bao giờ có trong kết quả, chỉ có 4 ký tự cuối | `src/main/java/com/company/logicstic/ai/provider/AiProviderController.java :: AiProviderController.get` |
| API-AI-19 PUT /api/ai/provider | AiProviderDtos.SaveRequest | ResponseEntity<ApiResponse<AiProviderDtos.SettingsView>> | Thiếu khóa và chưa lưu khóa nào: 400 `AI_API_KEY_REQUIRED`; máy chủ chưa có khóa mã hóa: 503 `AI_KEY_STORAGE_NOT_CONFIGURED` | `src/main/java/com/company/logicstic/ai/provider/AiProviderController.java :: AiProviderController.save` |
| API-AI-20 POST /api/ai/provider/test | AiProviderDtos.TestRequest | ResponseEntity<ApiResponse<AiProviderDtos.TestResult>> | Khóa sai hay dịch vụ lỗi vẫn trả 200, xem `status`; khóa đã lưu không đọc được: 409 `AI_API_KEY_UNREADABLE` | `src/main/java/com/company/logicstic/ai/provider/AiProviderController.java :: AiProviderController.test` |
| API-AI-21 DELETE /api/ai/provider/keys/{provider} | — | ResponseEntity<ApiResponse<AiProviderDtos.SettingsView>> | Xóa khóa đang dùng thì công ty quay về theo cài đặt của máy chủ | `src/main/java/com/company/logicstic/ai/provider/AiProviderController.java :: AiProviderController.removeKey` |

## Request fields từ DTO

### AnswerRequest

`src/main/java/com/company/logicstic/ai/gap/dto/AiGapRequests.java :: AnswerRequest`

```java
String value,
boolean confirmProposed,
String notes
```

### CheckRequest

`src/main/java/com/company/logicstic/ai/gap/dto/AiGapRequests.java :: CheckRequest`

```java
List<UUID> loadIds
```

### DismissRequest

`src/main/java/com/company/logicstic/ai/gap/dto/AiGapRequests.java :: DismissRequest`

```java
@NotBlank @Size(max = 1000) String reason
```

### OverviewRequest

`src/main/java/com/company/logicstic/ai/dispatch/dto/AiDispatchDtos.java :: OverviewRequest`

```java
@NotNull @Size(min = 1, max = 100) List<UUID> loadIds
```

### RejectRequest

`src/main/java/com/company/logicstic/ai/dispatch/dto/AiDispatchDtos.java :: RejectRequest`

```java
@NotBlank @Size(max = 1000) String reason
```

### RerunRequest

`src/main/java/com/company/logicstic/ai/dispatch/dto/AiDispatchDtos.java :: RerunRequest`

```java
@NotBlank String target // "gap", "dispatch", "both"
```

### RunRequest

`src/main/java/com/company/logicstic/ai/dispatch/dto/AiDispatchDtos.java :: RunRequest`

```java
@NotNull UUID loadId,
String mode, // "HumanInTheLoop" (default), "Autonomous" (locked)
Integer maxSuggestions,
String instructions
```

## JSON shape

```json
{"success":true,"code":"OK","message":"Request completed successfully","data":{},"errors":[],"meta":{}}
```

Đây là shape minh họa của ApiResponse, không phải payload cụ thể của từng endpoint; field thực tế xem DTO nêu trên. `src/main/java/com/company/logicstic/dto/ApiResponse.java :: success`.
