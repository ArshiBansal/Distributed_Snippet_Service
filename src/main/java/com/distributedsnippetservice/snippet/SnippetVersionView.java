package com.distributedsnippetservice.snippet;

import java.time.Instant;

public record SnippetVersionView(
        int version,
        String title,
        String content,
        String language,
        Visibility visibility,
        Instant createdAt) {
    public static SnippetVersionView from(SnippetVersion version) {
        return new SnippetVersionView(
                version.getVersionNumber(), version.getTitle(), version.getContent(),
                version.getLanguage(), version.getVisibility(), version.getCreatedAt());
    }
}
