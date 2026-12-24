package com.distributedsnippetservice.workspace;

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

import java.time.Instant;

@Entity
@Table(name = "workspace_activity")
public class WorkspaceActivity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "workspace_id", nullable = false)
    private Workspace workspace;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "actor_account_id")
    private Account actor;

    @Column(name = "actor_username", nullable = false, length = 32)
    private String actorUsername;

    @Column(nullable = false, length = 240)
    private String details;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected WorkspaceActivity() {
    }

    public WorkspaceActivity(Workspace workspace, Account actor, String details, Instant createdAt) {
        this.workspace = workspace;
        this.actor = actor;
        this.actorUsername = actor.getUsername();
        this.details = details;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public String getActorUsername() { return actorUsername; }
    public String getDetails() { return details; }
    public Instant getCreatedAt() { return createdAt; }
}
