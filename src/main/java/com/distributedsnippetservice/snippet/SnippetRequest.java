package com.distributedsnippetservice.snippet;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record SnippetRequest(
        @NotBlank(message = "Title must contain 1 to 120 characters.")
        @Size(max = 120, message = "Title must contain 1 to 120 characters.")
        String title,
        @NotBlank(message = "Snippet content cannot be empty.")
        String content,
        @NotBlank(message = "Language is required.")
        @Pattern(regexp = "^[A-Za-z0-9_+#.-]{1,32}$", message = "Language must be 1 to 32 letters, numbers, or . _ + # - characters.")
        String language,
        @NotBlank(message = "Visibility is required.")
        String visibility,
        @Size(max = 72, message = "Snippet password must be no more than 72 characters.")
        String password,
        Long expiresIn,
        boolean keepExpiration,
        boolean clearPassword) {
}
