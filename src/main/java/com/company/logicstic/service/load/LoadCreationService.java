package com.company.logicstic.service.load;

import com.company.logicstic.dto.load.CreateLoadRequest;
import com.company.logicstic.dto.load.LoadView;
import com.company.logicstic.service.rating.LoadPricingGuard;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Tạo Load và ghi quyết định giá (load_pricing_decisions) trong CÙNG một transaction:
 * không có Load nào được lưu mà thiếu audit nguồn gốc giá. Việc kiểm giá (có gọi mạng)
 * đã xong ở LoadPricingGuard trước khi vào đây.
 */
@Service
@RequiredArgsConstructor
public class LoadCreationService {
    private final LoadService loads;
    private final JdbcTemplate jdbc;
    private final Clock clock;

    @Transactional
    public LoadView create(CreateLoadRequest request, LoadPricingGuard.Decision decision) {
        LoadView view = loads.create(request);
        var quote = decision.quote();
        jdbc.update(
                """
                insert into load_pricing_decisions(id, load_id, source, currency, final_amount, quoted_amount,
                quote_rule_id, quote_rule_version, quote_input_hash, quote_result_hash, reason, actor_id, actor_subject, decided_at)
                values (?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                """,
                UUID.randomUUID(),
                view.id(),
                decision.source(),
                decision.currency(),
                decision.finalAmount(),
                quote == null ? null : quote.subtotal(),
                quote == null ? null : quote.ruleId(),
                quote == null ? null : quote.ruleVersion(),
                quote == null ? null : quote.inputHash(),
                quote == null ? null : quote.resultHash(),
                decision.reason(),
                decision.actorId(),
                decision.actorSubject(),
                OffsetDateTime.now(clock));
        return view;
    }
}
