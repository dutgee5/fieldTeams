CREATE TABLE users (
                       id UUID PRIMARY KEY,
                       username VARCHAR(64) NOT NULL UNIQUE,
                       password_hash VARCHAR(255) NOT NULL,
                       role VARCHAR(32) NOT NULL
);

CREATE TABLE refresh_tokens (
                                id UUID PRIMARY KEY,
                                user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
                                token_hash VARCHAR(128) NOT NULL UNIQUE,
                                expires_at_epoch_sec BIGINT NOT NULL,
                                revoked BOOLEAN NOT NULL DEFAULT FALSE
);

CREATE TABLE field_records (
                               id UUID PRIMARY KEY,
                               owner_id UUID NOT NULL REFERENCES users(id),
                               payload TEXT NOT NULL,
                               version BIGINT NOT NULL DEFAULT 1,
                               updated_at_epoch_ms BIGINT NOT NULL
);

CREATE TABLE sync_operations (
                                 operation_id VARCHAR(128) PRIMARY KEY,
                                 user_id UUID NOT NULL REFERENCES users(id),
                                 status VARCHAR(32) NOT NULL,
                                 response_json TEXT NOT NULL,
                                 created_at_epoch_ms BIGINT NOT NULL
);
