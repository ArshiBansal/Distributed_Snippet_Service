package com.distributedsnippetservice.workspace;

import com.distributedsnippetservice.account.Account;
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
@Table(name = "workspace_members", uniqueConstraints = @UniqueConstraint(
        name = "workspace_members_workspace_account_key", columnNames = {"workspace_id", "account_id"}))
public class WorkspaceMember {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "workspace_id", nullable = false)
    private Workspace workspace;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id", nullable = false)
    private Account account;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private WorkspaceRole role;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected WorkspaceMember() {
    }

    public WorkspaceMember(Workspace workspace, Account account, WorkspaceRole role) {
        this.workspace = workspace;
        this.account = account;
        this.role = role;
        this.createdAt = Instant.now();
    }

    public void setRole(WorkspaceRole role) { this.role = role; }
    public Workspace getWorkspace() { return workspace; }
    public Account getAccount() { return account; }
    public WorkspaceRole getRole() { return role; }
}
