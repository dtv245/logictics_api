-- V57: Add concurrency control (version) and TTL (expires_at) to ai_dispatch_decisions
ALTER TABLE public.ai_dispatch_decisions
  ADD COLUMN IF NOT EXISTS version bigint NOT NULL DEFAULT 0,
  ADD COLUMN IF NOT EXISTS expires_at timestamptz;

-- Backfill default 30-minute expiration for active Suggested decisions
UPDATE public.ai_dispatch_decisions
  SET expires_at = created_at + interval '30 minutes'
  WHERE expires_at IS NULL AND status = 'Suggested';
