package com.distributedsnippetservice.workspace;

public record WorkspaceMemberView(Long accountId, String username, WorkspaceRole role) {
    static WorkspaceMemberView from(WorkspaceMember member) {
        return new WorkspaceMemberView(
                member.getAccount().getId(), member.getAccount().getUsername(), member.getRole());
    }
}
