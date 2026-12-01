CREATE TABLE users(
    id             UUID           PRIMARY KEY,
    email          VARCHAR(255)   NOT NULL UNIQUE,
    password_hash  VARCHAR(255)   NOT NULL,
    full_name      VARCHAR(120)   NOT NULL,
    role           VARCHAR(20)    NOT NULL CHECK(role IN ('USER', 'ADMIN')),
    created_at     TIMESTAMPTZ    NOT NULL DEFAULT now()
);

CREATE TABLE wallets (
    id         UUID          PRIMARY KEY,
    user_id    UUID          REFERENCES users (id),
    type       VARCHAR(20)   NOT NULL CHECK (type IN ('USER', 'SYSTEM')),
    currency   VARCHAR(3)    NOT NULL DEFAULT 'INR',
    balance    NUMERIC(19,4) NOT NULL DEFAULT 0,
    version    BIGINT        NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT chk_wallet_owner
        CHECK ((type = 'USER' AND user_id IS NOT NULL) OR (type = 'SYSTEM' AND user_id IS NULL)),
    CONSTRAINT chk_wallet_balance
        CHECK (type = 'SYSTEM' OR balance >= 0)
);

CREATE UNIQUE INDEX uq_wallets_user ON wallets (user_id) WHERE user_id IS NOT NULL;

CREATE TABLE transactions (
    id              UUID         PRIMARY KEY,
    type            VARCHAR(20)  NOT NULL CHECK (type IN ('DEPOSIT', 'WITHDRAWAL', 'TRANSFER')),
    idempotency_key VARCHAR(100) NOT NULL UNIQUE,
    description     VARCHAR(255),
    initiated_by    UUID         REFERENCES users (id),
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE ledger_entries (
    id             UUID          PRIMARY KEY,
    transaction_id UUID          NOT NULL REFERENCES transactions (id),
    wallet_id      UUID          NOT NULL REFERENCES wallets (id),
    direction      VARCHAR(10)   NOT NULL CHECK (direction IN ('DEBIT', 'CREDIT')),
    amount         NUMERIC(19,4) NOT NULL CHECK (amount > 0),
    balance_after  NUMERIC(19,4) NOT NULL,
    created_at     TIMESTAMPTZ   NOT NULL DEFAULT now()
);

CREATE INDEX idx_entries_wallet_created ON ledger_entries (wallet_id, created_at DESC);
CREATE INDEX idx_entries_transaction ON ledger_entries (transaction_id);