CREATE TABLE device_pairing_token (
    token_hash VARCHAR(255) PRIMARY KEY,
    label      VARCHAR(100) NOT NULL,
    created_at TIMESTAMPTZ  NOT NULL,
    used_at    TIMESTAMPTZ
);

-- A label is only meant to distinguish pending pairings from each other (it has no purpose once
-- its token is spent, and a spent token's label shouldn't block reusing that name later) -- so
-- the uniqueness is scoped to still-unused tokens, not the column as a whole.
CREATE UNIQUE INDEX idx_device_pairing_token_pending_label
    ON device_pairing_token (label) WHERE used_at IS NULL;

CREATE TABLE gateway_device (
    id                VARCHAR(30)  PRIMARY KEY,
    label             VARCHAR(100) NOT NULL UNIQUE,
    gateway_number    VARCHAR(20)  NOT NULL,
    credential_hash   VARCHAR(255) NOT NULL UNIQUE,
    app_version       VARCHAR(50),
    android_version   VARCHAR(50),
    last_heartbeat_at TIMESTAMPTZ,
    last_selected_at  TIMESTAMPTZ,
    health            VARCHAR(20)  NOT NULL DEFAULT 'HEALTHY',
    paired_at         TIMESTAMPTZ  NOT NULL,
    revoked_at        TIMESTAMPTZ
);

-- verification.gateway_device_id had no FK in V3 (this table didn't exist yet); add it now that
-- gateway_device does (M1-T4's own comment flagged this as M2's job).
ALTER TABLE verification
    ADD CONSTRAINT fk_verification_gateway_device
    FOREIGN KEY (gateway_device_id) REFERENCES gateway_device (id);
