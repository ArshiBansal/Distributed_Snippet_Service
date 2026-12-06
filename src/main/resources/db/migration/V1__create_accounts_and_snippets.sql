CREATE TABLE accounts (
    id BIGSERIAL PRIMARY KEY,
    username VARCHAR(32) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE UNIQUE INDEX accounts_username_lower_unique ON accounts (LOWER(username));

CREATE TABLE snippets (
    id VARCHAR(32) PRIMARY KEY,
    owner_id BIGINT NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
    title VARCHAR(120) NOT NULL,
    content TEXT NOT NULL,
    language VARCHAR(32) NOT NULL,
    visibility VARCHAR(16) NOT NULL CHECK (visibility IN ('PUBLIC', 'UNLISTED', 'PRIVATE')),
    password_hash VARCHAR(100),
    expires_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    current_version INTEGER NOT NULL DEFAULT 1 CHECK (current_version > 0),
    CHECK (length(content) > 0)
);

CREATE INDEX snippets_public_created_idx ON snippets (created_at DESC)
    WHERE visibility = 'PUBLIC';
CREATE INDEX snippets_owner_updated_idx ON snippets (owner_id, updated_at DESC);
CREATE INDEX snippets_expiration_idx ON snippets (expires_at)
    WHERE expires_at IS NOT NULL;

CREATE TABLE snippet_versions (
    id BIGSERIAL PRIMARY KEY,
    snippet_id VARCHAR(32) NOT NULL REFERENCES snippets(id) ON DELETE CASCADE,
    version_number INTEGER NOT NULL CHECK (version_number > 0),
    title VARCHAR(120) NOT NULL,
    content TEXT NOT NULL,
    language VARCHAR(32) NOT NULL,
    visibility VARCHAR(16) NOT NULL CHECK (visibility IN ('PUBLIC', 'UNLISTED', 'PRIVATE')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (snippet_id, version_number)
);

CREATE INDEX snippet_versions_history_idx ON snippet_versions (snippet_id, version_number DESC);
