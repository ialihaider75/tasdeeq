CREATE TABLE client_app (
    id           VARCHAR(30)  PRIMARY KEY,
    -- Normalised (trim + lowercase) by ClientAppService before insert, so a plain UNIQUE
    -- constraint is enough -- no functional index on lower(name) needed.
    name         VARCHAR(100) NOT NULL UNIQUE,
    display_name VARCHAR(100) NOT NULL,
    status       VARCHAR(20)  NOT NULL,
    config_json  JSONB        NOT NULL DEFAULT '{}'::jsonb,
    created_at   TIMESTAMPTZ  NOT NULL
);

CREATE TABLE api_key (
    id             VARCHAR(30)  PRIMARY KEY,
    client_app_id  VARCHAR(30)  NOT NULL REFERENCES client_app (id),
    prefix         VARCHAR(16)  NOT NULL,
    hash           VARCHAR(64)  NOT NULL,
    scopes         VARCHAR(200) NOT NULL DEFAULT '',
    last_used_at   TIMESTAMPTZ,
    revoked_at     TIMESTAMPTZ
);

CREATE INDEX idx_api_key_hash ON api_key (hash);
CREATE INDEX idx_api_key_client_app_id ON api_key (client_app_id);
