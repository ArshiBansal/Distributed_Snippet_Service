package com.distributedsnippetservice.workspace;

import java.time.Instant;

public record WorkspaceActivityView(Long id, String actorUsername, String details, Instant createdAt) {
    public static WorkspaceActivityView from(WorkspaceActivity activity) {
        return new WorkspaceActivityView(
                activity.getId(), activity.getActorUsername(), activity.getDetails(), activity.getCreatedAt());
    }
}
