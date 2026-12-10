CREATE TABLE workspaces (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(80) NOT NULL,
    owner_id BIGINT NOT NULL REFERENCES accounts(id) ON DELETE RESTRICT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE workspace_members (
    id BIGSERIAL PRIMARY KEY,
    workspace_id BIGINT NOT NULL REFERENCES workspaces(id) ON DELETE CASCADE,
    account_id BIGINT NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
    role VARCHAR(16) NOT NULL CHECK (role IN ('OWNER', 'EDITOR', 'VIEWER')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT workspace_members_workspace_account_key UNIQUE (workspace_id, account_id)
);

CREATE INDEX workspace_members_account_idx ON workspace_members (account_id, workspace_id);

ALTER TABLE snippets
    ADD COLUMN workspace_id BIGINT REFERENCES workspaces(id) ON DELETE CASCADE;

CREATE INDEX snippets_workspace_updated_idx ON snippets (workspace_id, updated_at DESC)
    WHERE workspace_id IS NOT NULL;
