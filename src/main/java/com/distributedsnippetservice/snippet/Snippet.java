package com.distributedsnippetservice.snippet;

import com.distributedsnippetservice.account.Account;
import com.distributedsnippetservice.workspace.Workspace;
import jakarta.persistence.Column;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;

@Entity
@Table(name = "snippets")
public class Snippet {
    @Id
    @Column(length = 32)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id", nullable = false)
    private Account owner;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "workspace_id")
    private Workspace workspace;

    @Column(nullable = false, length = 120)
    private String title;

    @Column(nullable = false, columnDefinition = "text")
    private String content;

    @Column(nullable = false, length = 32)
    private String language;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Visibility visibility;

    @Column(name = "password_hash", length = 100)
    private String passwordHash;

    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "current_version", nullable = false)
    private int currentVersion;

    @Version
    @Column(name = "lock_version", nullable = false)
    private long lockVersion;

    @ElementCollection
    @CollectionTable(name = "snippet_tags", joinColumns = @JoinColumn(name = "snippet_id"))
    @Column(name = "tag", nullable = false, length = 24)
    private Set<String> tags = new LinkedHashSet<>();

    protected Snippet() {
    }

    public Snippet(String id, Account owner, String title, String content, String language,
                   Visibility visibility, String passwordHash, Instant expiresAt, Instant now) {
        this(id, owner, null, title, content, language, visibility, passwordHash, expiresAt, now);
    }

    public Snippet(String id, Account owner, Workspace workspace, String title, String content, String language,
                   Visibility visibility, String passwordHash, Instant expiresAt, Instant now) {
        this.id = id;
        this.owner = owner;
        this.workspace = workspace;
        this.title = title;
        this.content = content;
        this.language = language;
        this.visibility = visibility;
        this.passwordHash = passwordHash;
        this.expiresAt = expiresAt;
        this.createdAt = now;
        this.updatedAt = now;
        this.currentVersion = 1;
    }

    public void update(String title, String content, String language, Visibility visibility,
                       String passwordHash, Instant expiresAt, Instant now) {
        this.title = title;
        this.content = content;
        this.language = language;
        this.visibility = visibility;
        this.passwordHash = passwordHash;
        this.expiresAt = expiresAt;
        this.updatedAt = now;
        this.currentVersion++;
    }

    public void replaceTags(Set<String> tags) {
        this.tags.clear();
        this.tags.addAll(tags);
    }

    public Snippet copyWithId(String newId) {
        Snippet copy = new Snippet(
                newId, owner, workspace, title, content, language, visibility, passwordHash, expiresAt, createdAt);
        copy.updatedAt = updatedAt;
        copy.currentVersion = currentVersion;
        copy.replaceTags(tags);
        return copy;
    }

    public String getId() { return id; }
    public Account getOwner() { return owner; }
    public Workspace getWorkspace() { return workspace; }
    public String getTitle() { return title; }
    public String getContent() { return content; }
    public String getLanguage() { return language; }
    public Visibility getVisibility() { return visibility; }
    public String getPasswordHash() { return passwordHash; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public int getCurrentVersion() { return currentVersion; }
    public Set<String> getTags() { return Set.copyOf(tags); }
}
