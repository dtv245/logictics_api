-- Which external AI service a company uses for dispatch, chosen on the AI settings screen.
-- No active row: the company follows the server's own AI_LLM_* configuration.
CREATE TABLE public.ai_provider_settings (
    id uuid NOT NULL,
    tenant_id varchar(100) NOT NULL,
    -- 'None' switches the external service off for this company.
    provider varchar(20) NOT NULL,
    is_active boolean NOT NULL DEFAULT false,
    -- NULL: the provider's default model.
    model varchar(100),
    -- AES/GCM text; the plain key is never stored nor returned by the API.
    api_key_encrypted text,
    api_key_last4 varchar(4),
    updated_by_id uuid NOT NULL,
    updated_at timestamp with time zone NOT NULL,
    CONSTRAINT pk_ai_provider_settings PRIMARY KEY (id),
    CONSTRAINT uq_ai_provider_settings_tenant_provider UNIQUE (tenant_id, provider),
    CONSTRAINT ck_ai_provider_settings_provider CHECK (provider IN ('None', 'Groq', 'Gemini')),
    CONSTRAINT ck_ai_provider_settings_key
        CHECK ((provider = 'None') = (api_key_encrypted IS NULL)),
    CONSTRAINT ck_ai_provider_settings_last4
        CHECK ((api_key_encrypted IS NULL) = (api_key_last4 IS NULL))
);
-- One provider in use per company.
CREATE UNIQUE INDEX ux_ai_provider_settings_active
    ON public.ai_provider_settings (tenant_id) WHERE is_active;
