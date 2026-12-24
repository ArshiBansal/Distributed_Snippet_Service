CREATE TABLE workspace_invitations (
    id BIGSERIAL PRIMARY KEY,
    workspace_id BIGINT NOT NULL REFERENCES workspaces(id) ON DELETE CASCADE,
    invitee_account_id BIGINT NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
    invited_by_account_id BIGINT REFERENCES accounts(id) ON DELETE SET NULL,
    role VARCHAR(16) NOT NULL CHECK (role IN ('EDITOR', 'VIEWER')),
    status VARCHAR(16) NOT NULL CHECK (status IN ('PENDING', 'ACCEPTED', 'DECLINED', 'CANCELLED', 'EXPIRED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at TIMESTAMPTZ NOT NULL,
    responded_at TIMESTAMPTZ
);

CREATE UNIQUE INDEX workspace_invitations_one_pending_idx
    ON workspace_invitations (workspace_id, invitee_account_id)
    WHERE status = 'PENDING';

CREATE INDEX workspace_invitations_inbox_idx
    ON workspace_invitations (invitee_account_id, created_at DESC)
    WHERE status = 'PENDING';

CREATE INDEX workspace_invitations_workspace_idx
    ON workspace_invitations (workspace_id, created_at DESC)
    WHERE status = 'PENDING';

CREATE TABLE workspace_activity (
    id BIGSERIAL PRIMARY KEY,
    workspace_id BIGINT NOT NULL REFERENCES workspaces(id) ON DELETE CASCADE,
    actor_account_id BIGINT REFERENCES accounts(id) ON DELETE SET NULL,
    actor_username VARCHAR(32) NOT NULL,
    details VARCHAR(240) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX workspace_activity_recent_idx
    ON workspace_activity (workspace_id, created_at DESC, id DESC);
