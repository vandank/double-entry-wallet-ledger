-- Idempotency hardening (Phase 3B).
--
-- 1. Remember a SHA-256 fingerprint of the original request, so a reused Idempotency-Key with a
--    DIFFERENT payload can be rejected instead of silently returning the old result.
--    Nullable because transactions written before V4 have no fingerprint.
--    (ADD COLUMN is DDL, so the append-only row triggers from V3 do not fire.)
ALTER TABLE transactions ADD COLUMN request_hash VARCHAR(64);

-- 2. Give the unique constraint an explicit, stable name. The application recognises a duplicate
--    key race by this name, so it must not depend on Postgres' auto-generated naming.
ALTER TABLE transactions
    RENAME CONSTRAINT transactions_idempotency_key_key TO uq_transactions_idempotency_key;
