package com.distributedsnippetservice.workspace;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class WorkspaceRequests {
    private WorkspaceRequests() {
    }

    public record Create(
            @NotBlank(message = "Workspace name is required.")
            @Size(max = 80, message = "Workspace names must be 80 characters or fewer.")
            String name) {
    }

    public record Member(
            @NotBlank(message = "Username is required.")
            @Pattern(regexp = "^[A-Za-z0-9_]{3,32}$", message = "Enter an existing username.")
            String username,
            @NotNull(message = "Choose editor or viewer access.")
            WorkspaceRole role) {
    }

    public record Transfer(@NotNull(message = "Choose a workspace member.") Long accountId) {
    }
}
