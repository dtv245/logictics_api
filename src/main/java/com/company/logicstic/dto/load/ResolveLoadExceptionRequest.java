package com.company.logicstic.dto.load;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ResolveLoadExceptionRequest(
        @NotBlank @Size(max = 1000) String resolution) {}
