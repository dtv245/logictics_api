# Hợp đồng API DOCUMENT

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Hợp đồng API DOCUMENT |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

Schema dưới đây ghi tên DTO và Java signature được kiểm tra từ controller; JSON phải theo serialization/validation annotation trong DTO. Success envelope và lỗi dùng [01-conventions](../01-conventions.md).

| API | Request | Response | Validation/lỗi cần đọc | Bằng chứng |
|---|---|---|---|---|
| API-DOCUMENT-01 GET /api/documents | — | ResponseEntity<ApiResponse<PagedResponse<DocumentView>>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/system/DocumentController.java :: DocumentController.search` |
| API-DOCUMENT-02 DELETE /api/documents/{id} | — | ResponseEntity<ApiResponse<Void>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/system/DocumentController.java :: DocumentController.delete` |
| API-DOCUMENT-03 GET /api/documents/{id} | — | ResponseEntity<ApiResponse<DocumentView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/system/DocumentController.java :: DocumentController.getById` |

## Request fields từ DTO

[Unverified] Không trích được request DTO trong module này.

## JSON shape

```json
{"success":true,"code":"OK","message":"Request completed successfully","data":{},"errors":[],"meta":{}}
```

Đây là shape minh họa của ApiResponse, không phải payload cụ thể của từng endpoint; field thực tế xem DTO nêu trên. `src/main/java/com/company/logicstic/dto/ApiResponse.java :: success`.
