package com.company.logicstic.dto.load;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/**
 * Nguồn gốc giá cước khi tạo Load.
 * <ul>
 *   <li>{@code QUOTE}: giá lấy từ POST /api/rating/quote; backend tính lại và so {@code quoteResultHash} + số tiền.</li>
 *   <li>{@code MANUAL}: giá nhập tay; chỉ ADMIN/ACCOUNTANT, bắt buộc {@code reason}; ghi audit kèm giá báo trước đó.</li>
 * </ul>
 */
public record LoadPricingProvenance(
        @NotBlank @Pattern(regexp = "QUOTE|MANUAL", message = "pricing.source must be QUOTE or MANUAL")
        String source,

        @Size(max = 128) String quoteInputHash,
        @Size(max = 128) String quoteResultHash,
        @Size(max = 500) String reason,
        /** Ngày áp giá đã dùng khi báo giá (ngày lấy hàng theo lịch người dùng). Bắt buộc với QUOTE. */
        LocalDate pricingDate) {}
