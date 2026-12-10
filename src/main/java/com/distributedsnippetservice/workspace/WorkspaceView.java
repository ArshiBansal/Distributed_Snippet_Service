package com.distributedsnippetservice.workspace;

public record WorkspaceView(Long id, String name, WorkspaceRole role, boolean owned) {
    static WorkspaceView from(Workspace workspace, WorkspaceRole role, Long accountId) {
        return new WorkspaceView(workspace.getId(), workspace.getName(), role,
                workspace.getOwner().getId().equals(accountId));
    }
}
