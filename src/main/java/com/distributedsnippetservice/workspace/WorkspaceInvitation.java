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

import java.time.Instant;

@Entity
@Table(name = "workspace_invitations")
public class WorkspaceInvitation {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "workspace_id", nullable = false)
    private Workspace workspace;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "invitee_account_id", nullable = false)
    private Account invitee;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "invited_by_account_id")
    private Account invitedBy;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private WorkspaceRole role;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private WorkspaceInvitationStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    @Column(name = "responded_at")
    private Instant respondedAt;

    protected WorkspaceInvitation() {
    }

    public WorkspaceInvitation(
            Workspace workspace, Account invitee, Account invitedBy, WorkspaceRole role,
            Instant createdAt, Instant expiresAt) {
        this.workspace = workspace;
        this.invitee = invitee;
        this.invitedBy = invitedBy;
        this.role = role;
        this.status = WorkspaceInvitationStatus.PENDING;
        this.createdAt = createdAt;
        this.expiresAt = expiresAt;
    }

    public void respond(WorkspaceInvitationStatus response, Instant respondedAt) {
        this.status = response;
        this.respondedAt = respondedAt;
    }

    public Long getId() { return id; }
    public Workspace getWorkspace() { return workspace; }
    public Account getInvitee() { return invitee; }
    public Account getInvitedBy() { return invitedBy; }
    public WorkspaceRole getRole() { return role; }
    public WorkspaceInvitationStatus getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getExpiresAt() { return expiresAt; }
}
