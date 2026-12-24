package com.distributedsnippetservice.workspace;

import java.time.Instant;

public record WorkspaceInvitationView(
        Long id,
        Long workspaceId,
        String workspaceName,
        String inviteeUsername,
        String invitedByUsername,
        WorkspaceRole role,
        Instant createdAt,
        Instant expiresAt) {

    public static WorkspaceInvitationView from(WorkspaceInvitation invitation) {
        return new WorkspaceInvitationView(
                invitation.getId(),
                invitation.getWorkspace().getId(),
                invitation.getWorkspace().getName(),
                invitation.getInvitee().getUsername(),
                invitation.getInvitedBy() == null ? null : invitation.getInvitedBy().getUsername(),
                invitation.getRole(),
                invitation.getCreatedAt(),
                invitation.getExpiresAt());
    }
}
