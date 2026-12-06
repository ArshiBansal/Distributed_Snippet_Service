package com.distributedsnippetservice.account;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class AuthRequests {
    private AuthRequests() {
    }

    public record Credentials(
            @NotBlank(message = "Username is required.")
            @Pattern(regexp = "^[A-Za-z0-9_]{3,32}$", message = "Username must be 3 to 32 letters, numbers, or underscores.")
            String username,
            @NotBlank(message = "Password is required.")
            @Size(min = 10, max = 72, message = "Password must be between 10 and 72 characters.")
            String password) {
    }
}
