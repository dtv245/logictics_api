-- Audit bất biến cho nguồn gốc giá cước khi tạo Load.
-- QUOTE: giá khớp báo giá máy chủ (rule + hash). MANUAL: giá nhập tay, bắt buộc lý do + nhân viên.
-- UNVERIFIED: client cũ không gửi pricing (chỉ khi app.loads.pricing.require-provenance=false).
CREATE TABLE load_pricing_decisions (
    id UUID PRIMARY KEY,
    -- Xóa Load (tính năng hiện có) xóa luôn audit giá của nó; mọi sửa đổi khác bị chặn.
    load_id UUID NOT NULL REFERENCES loads(id) ON DELETE CASCADE,
    source VARCHAR(16) NOT NULL CHECK (source IN ('QUOTE', 'MANUAL', 'UNVERIFIED')),
    currency VARCHAR(3) NOT NULL,
    final_amount NUMERIC(18, 2) NOT NULL,
    quoted_amount NUMERIC(18, 2),
    quote_rule_id UUID,
    quote_rule_version INTEGER,
    quote_input_hash VARCHAR(128),
    quote_result_hash VARCHAR(128),
    reason TEXT,
    actor_id UUID REFERENCES employees(id),
    actor_subject TEXT NOT NULL CHECK (length(btrim(actor_subject)) > 0),
    decided_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT ck_load_pricing_quote CHECK (
        source <> 'QUOTE' OR (quoted_amount IS NOT NULL AND quote_rule_id IS NOT NULL AND quote_result_hash IS NOT NULL)),
    CONSTRAINT ck_load_pricing_manual CHECK (
        source <> 'MANUAL' OR (reason IS NOT NULL AND length(btrim(reason)) > 0 AND actor_id IS NOT NULL))
);

CREATE INDEX idx_load_pricing_decisions_load ON load_pricing_decisions(load_id, decided_at);

CREATE FUNCTION guard_load_pricing_decisions() RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'Load pricing decisions cannot be edited' USING ERRCODE = '23514';
END;
$$;
CREATE TRIGGER immutable_load_pricing_decisions
    BEFORE UPDATE ON load_pricing_decisions
    FOR EACH ROW EXECUTE FUNCTION guard_load_pricing_decisions();
