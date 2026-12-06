package com.distributedsnippetservice.snippet;

import java.time.Instant;

public record SnippetView(
        String id,
        String title,
        String content,
        String language,
        Visibility visibility,
        Instant createdAt,
        Instant updatedAt,
        Instant expiresAt,
        int version,
        boolean hasPassword,
        boolean isOwner) {
    public static SnippetView from(Snippet snippet, boolean isOwner) {
        return new SnippetView(
                snippet.getId(), snippet.getTitle(), snippet.getContent(), snippet.getLanguage(),
                snippet.getVisibility(), snippet.getCreatedAt(), snippet.getUpdatedAt(), snippet.getExpiresAt(),
                snippet.getCurrentVersion(), snippet.getPasswordHash() != null, isOwner);
    }
}
