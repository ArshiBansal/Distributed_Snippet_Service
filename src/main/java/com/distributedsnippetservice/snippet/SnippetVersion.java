package com.distributedsnippetservice.snippet;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;

@Entity
@Table(name = "snippet_versions", uniqueConstraints = {
        @UniqueConstraint(name = "snippet_versions_snippet_id_version_number_key",
                columnNames = {"snippet_id", "version_number"})
})
public class SnippetVersion {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "snippet_id", nullable = false, updatable = false)
    private Snippet snippet;

    @Column(name = "version_number", nullable = false, updatable = false)
    private int versionNumber;

    @Column(nullable = false, length = 120, updatable = false)
    private String title;

    @Column(nullable = false, columnDefinition = "text", updatable = false)
    private String content;

    @Column(nullable = false, length = 32, updatable = false)
    private String language;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16, updatable = false)
    private Visibility visibility;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected SnippetVersion() {
    }

    public SnippetVersion(Snippet snippet, int versionNumber, String title, String content,
                          String language, Visibility visibility, Instant createdAt) {
        this.snippet = snippet;
        this.versionNumber = versionNumber;
        this.title = title;
        this.content = content;
        this.language = language;
        this.visibility = visibility;
        this.createdAt = createdAt;
    }

    public int getVersionNumber() { return versionNumber; }
    public String getTitle() { return title; }
    public String getContent() { return content; }
    public String getLanguage() { return language; }
    public Visibility getVisibility() { return visibility; }
    public Instant getCreatedAt() { return createdAt; }
}
