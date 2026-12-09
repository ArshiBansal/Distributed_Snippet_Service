package com.distributedsnippetservice.snippet;

import java.io.Serializable;
import java.time.Instant;
import java.util.List;

public record SnippetSummary(
        String id,
        String title,
        String language,
        Visibility visibility,
        Instant createdAt,
        Instant updatedAt,
        Instant expiresAt,
        int version,
        boolean hasPassword,
        List<String> tags) implements Serializable {
    public static SnippetSummary from(Snippet snippet) {
        return new SnippetSummary(
                snippet.getId(), snippet.getTitle(), snippet.getLanguage(), snippet.getVisibility(),
                snippet.getCreatedAt(), snippet.getUpdatedAt(), snippet.getExpiresAt(),
                snippet.getCurrentVersion(), snippet.getPasswordHash() != null,
                snippet.getTags().stream().sorted().toList());
    }
}
