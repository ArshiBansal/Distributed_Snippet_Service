package com.distributedsnippetservice.snippet;

import com.distributedsnippetservice.account.Account;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
@Table(name = "snippet_favorites", uniqueConstraints = {
        @UniqueConstraint(name = "snippet_favorites_account_snippet_key", columnNames = {"account_id", "snippet_id"})
})
public class SnippetFavorite {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id", nullable = false)
    private Account account;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "snippet_id", nullable = false)
    private Snippet snippet;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected SnippetFavorite() {
    }

    public SnippetFavorite(Account account, Snippet snippet) {
        this.account = account;
        this.snippet = snippet;
        this.createdAt = Instant.now();
    }

    public Snippet getSnippet() {
        return snippet;
    }
}
