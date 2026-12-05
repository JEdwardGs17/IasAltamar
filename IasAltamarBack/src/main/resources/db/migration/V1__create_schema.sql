CREATE TABLE accounts (
    number    VARCHAR(10) PRIMARY KEY CHECK (number ~ '^[0-9]{10}$'),
    client_id VARCHAR(12) NOT NULL,
    type      VARCHAR(20) NOT NULL CHECK (type IN ('SAVINGS', 'CHECKING', 'BUSINESS_PAYROLL')),
    alias     VARCHAR(40) NOT NULL,
    status    VARCHAR(10) NOT NULL CHECK (status IN ('ACTIVE', 'BLOCKED')),
    balance   BIGINT      NOT NULL CHECK (balance >= 0)
);

CREATE INDEX ix_accounts_client ON accounts (client_id);

-- Transfer ids keep the business format T-0001; the number grows past four digits without truncation.
CREATE SEQUENCE transfer_id_seq;

CREATE FUNCTION next_transfer_id() RETURNS VARCHAR LANGUAGE sql AS
$$
SELECT 'T-' || lpad(n::text, greatest(4, length(n::text)), '0')
FROM (SELECT nextval('transfer_id_seq') AS n) seq
$$;

CREATE TABLE transfers (
    id                  VARCHAR(16) PRIMARY KEY DEFAULT next_transfer_id(),
    client_id           VARCHAR(12) NOT NULL,
    source_account      VARCHAR(10) NOT NULL REFERENCES accounts (number),
    -- No foreign key: a rejected transfer may target an account that does not exist.
    destination_account VARCHAR(10) NOT NULL,
    amount              BIGINT      NOT NULL CHECK (amount > 0),
    description         VARCHAR(60),
    status              VARCHAR(10) NOT NULL CHECK (status IN ('APPLIED', 'REJECTED')),
    rejection_reason    VARCHAR(40),
    created_at          TIMESTAMPTZ NOT NULL,
    idempotency_key     UUID,
    request_hash        CHAR(64),
    CONSTRAINT ck_transfers_reason CHECK ((status = 'APPLIED') = (rejection_reason IS NULL)),
    CONSTRAINT ck_transfers_idempotency CHECK ((idempotency_key IS NULL) = (request_hash IS NULL))
);

-- One transfer per client intention: the database guarantees it even if application code fails.
CREATE UNIQUE INDEX ux_transfers_client_idempotency ON transfers (client_id, idempotency_key);

-- History of an account, newest first, paginated by keyset (created_at, id).
CREATE INDEX ix_transfers_source_created ON transfers (source_account, created_at DESC, id DESC);

-- Daily limit: sum of the client's applied transfers inside one operating day.
CREATE INDEX ix_transfers_client_applied ON transfers (client_id, created_at) INCLUDE (amount)
    WHERE status = 'APPLIED';
