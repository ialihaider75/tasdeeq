CREATE TABLE verification (
    id                   VARCHAR(30)  PRIMARY KEY,
    -- Deliberately a plain id, not a JPA @ManyToOne to tenant.ClientAppEntity: client_app belongs
    -- to a different Spring Modulith module, and verification must never import another module's
    -- internal package (CLAUDE.md). The DB still enforces the FK below.
    client_app_id        VARCHAR(30)  NOT NULL REFERENCES client_app (id),
    claimed_number        VARCHAR(20),
    verified_number       VARCHAR(20),
    code_enc              VARCHAR(255) NOT NULL,
    status                VARCHAR(20)  NOT NULL,
    channel_verified_by   VARCHAR(30),
    -- No FK yet -- gateway_device doesn't exist until M2.
    gateway_device_id     VARCHAR(30),
    external_ref          VARCHAR(100),
    locale                VARCHAR(10),
    expires_at             TIMESTAMPTZ  NOT NULL,
    created_at             TIMESTAMPTZ  NOT NULL,
    version                BIGINT       NOT NULL DEFAULT 0
);

CREATE INDEX idx_verification_client_app_id ON verification (client_app_id);
-- Supports the expiry sweep's "status = PENDING AND expires_at < :now" poll (M1-T6).
CREATE INDEX idx_verification_status_expires_at ON verification (status, expires_at);

CREATE TABLE verification_event (
    id               VARCHAR(30)  PRIMARY KEY,
    verification_id  VARCHAR(30)  NOT NULL REFERENCES verification (id),
    seq              INT          NOT NULL,
    type             VARCHAR(30)  NOT NULL,
    payload_json     JSONB        NOT NULL DEFAULT '{}'::jsonb,
    occurred_at       TIMESTAMPTZ  NOT NULL,
    UNIQUE (verification_id, seq)
);

CREATE INDEX idx_verification_event_verification_id ON verification_event (verification_id);
