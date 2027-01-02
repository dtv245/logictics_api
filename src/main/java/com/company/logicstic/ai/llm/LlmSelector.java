package com.company.logicstic.ai.llm;

import java.util.Optional;

/** Which LLM dispatch uses for a company; empty means the deterministic ranking stands alone. */
@FunctionalInterface
public interface LlmSelector {

    Optional<Selection> forTenant(String tenantId);

    record Selection(AiProvider provider, String model, LlmClient client) {}
}
