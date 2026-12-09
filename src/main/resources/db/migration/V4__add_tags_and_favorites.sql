CREATE TABLE snippet_tags (
    snippet_id VARCHAR(32) NOT NULL REFERENCES snippets(id) ON DELETE CASCADE,
    tag VARCHAR(24) NOT NULL CHECK (tag ~ '^[a-z0-9][a-z0-9 _-]{0,23}$'),
    PRIMARY KEY (snippet_id, tag)
);

CREATE TABLE snippet_favorites (
    id BIGSERIAL PRIMARY KEY,
    account_id BIGINT NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
    snippet_id VARCHAR(32) NOT NULL REFERENCES snippets(id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT snippet_favorites_account_snippet_key UNIQUE (account_id, snippet_id)
);

CREATE INDEX snippet_favorites_account_created_idx ON snippet_favorites (account_id, created_at DESC);
