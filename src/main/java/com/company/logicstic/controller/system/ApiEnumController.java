package com.company.logicstic.controller.system;

import com.company.logicstic.common.ApiEnumVocabulary;
import com.company.logicstic.dto.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Publishes the status/type vocabulary so clients do not keep their own copies. */
@RestController
public class ApiEnumController {

    @Operation(
            summary = "List the allowed status/type values",
            description =
                    "Keys are <resource>.<field>; values are UPPER_SNAKE_CASE in display order. "
                            + "Writes accept any letter case and store the canonical value; other values return 400 ENUM_VALUE_INVALID.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @GetMapping("/api/meta/enums")
    public ResponseEntity<ApiResponse<Map<String, List<String>>>> enums(HttpServletRequest request) {
        return ResponseEntity.ok()
                .header("Cache-Control", "private, max-age=300")
                .body(ApiResponse.success(ApiEnumVocabulary.all(), request));
    }
}
