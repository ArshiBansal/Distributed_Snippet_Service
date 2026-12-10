package com.distributedsnippetservice.account;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public final class AuthRequests {
    private AuthRequests() {
    }

    public record Credentials(
            @NotBlank(message = "Username is required.")
            @Pattern(regexp = "^[A-Za-z0-9_]{3,32}$", message = "Username must be 3 to 32 letters, numbers, or underscores.")
            String username,
            @NotBlank(message = "Password is required.")
            String password) {
    }

    public record PasswordChange(
            @NotBlank(message = "Current password is required.") String currentPassword,
            @NotBlank(message = "New password is required.") String newPassword) {
    }

    public record PasswordConfirmation(
            @NotBlank(message = "Password is required.") String password) {
    }
}
