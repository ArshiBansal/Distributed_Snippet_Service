package com.distributedsnippetservice.workspace;

import com.distributedsnippetservice.account.Account;
import com.distributedsnippetservice.account.AccountRepository;
import com.distributedsnippetservice.common.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

@Service
public class WorkspaceService {
    private static final Duration INVITATION_LIFETIME = Duration.ofDays(7);

    private final WorkspaceRepository workspaces;
    private final WorkspaceMemberRepository members;
    private final AccountRepository accounts;
    private final WorkspaceInvitationRepository invitations;
    private final WorkspaceActivityRepository activity;

    public WorkspaceService(
            WorkspaceRepository workspaces,
            WorkspaceMemberRepository members,
            AccountRepository accounts,
            WorkspaceInvitationRepository invitations,
            WorkspaceActivityRepository activity) {
        this.workspaces = workspaces;
        this.members = members;
        this.accounts = accounts;
        this.invitations = invitations;
        this.activity = activity;
    }

    @Transactional
    public WorkspaceView create(Account owner, WorkspaceRequests.Create request) {
        String name = request.name().trim();
        if (name.isEmpty()) {
            throw ApiException.badRequest("Workspace name is required.");
        }
        Workspace workspace = workspaces.save(new Workspace(name, owner));
        members.save(new WorkspaceMember(workspace, owner, WorkspaceRole.OWNER));
        recordActivity(owner, workspace, "created workspace \"" + name + "\"");
        return WorkspaceView.from(workspace, WorkspaceRole.OWNER, owner.getId());
    }

    @Transactional(readOnly = true)
    public List<WorkspaceView> list(Account account) {
        return workspaces.findAllForAccount(account.getId()).stream()
                .map(workspace -> members.findRole(workspace.getId(), account.getId())
                        .map(role -> WorkspaceView.from(workspace, role, account.getId()))
                        .orElseThrow(() -> new IllegalStateException("Workspace membership disappeared.")))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<WorkspaceMemberView> members(Account account, Long workspaceId) {
        requireMember(account, workspaceId);
        return members.findByWorkspace_IdOrderByRoleAscAccount_UsernameAsc(workspaceId).stream()
                .map(WorkspaceMemberView::from)
                .toList();
    }

    @Transactional
    public WorkspaceInvitationView invite(Account actor, Long workspaceId, WorkspaceRequests.Member request) {
        Workspace workspace = requireOwnerForUpdate(actor, workspaceId);
        if (request.role() == WorkspaceRole.OWNER) {
            throw ApiException.badRequest("Use ownership transfer to assign an owner.");
        }
        Account invitee = accounts.findByUsernameIgnoreCase(request.username().trim())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Account not found."));
        if (invitee.getId().equals(actor.getId())) {
            throw ApiException.conflict("You are already a workspace member.");
        }
        if (members.findByWorkspace_IdAndAccount_Id(workspaceId, invitee.getId()).isPresent()) {
            throw ApiException.conflict("That account is already a workspace member.");
        }
        Instant now = Instant.now();
        invitations.expireOldPending(
                workspaceId, invitee.getId(), WorkspaceInvitationStatus.PENDING,
                WorkspaceInvitationStatus.EXPIRED, now);
        if (invitations.existsByWorkspace_IdAndInvitee_IdAndStatusAndExpiresAtAfter(
                workspaceId, invitee.getId(), WorkspaceInvitationStatus.PENDING, now)) {
            throw ApiException.conflict("That account already has a pending workspace invitation.");
        }
        WorkspaceInvitation invitation = invitations.save(new WorkspaceInvitation(
                workspace, invitee, actor, request.role(), now, now.plus(INVITATION_LIFETIME)));
        recordActivity(actor, workspace, "invited " + invitee.getUsername()
                + " as " + request.role().name().toLowerCase(java.util.Locale.ROOT));
        return WorkspaceInvitationView.from(invitation);
    }

    @Transactional(readOnly = true)
    public List<WorkspaceInvitationView> pendingInvitations(Account invitee) {
        return invitations.findTop100ByInvitee_IdAndStatusAndExpiresAtAfterOrderByCreatedAtDesc(
                        invitee.getId(), WorkspaceInvitationStatus.PENDING, Instant.now())
                .stream().map(WorkspaceInvitationView::from).toList();
    }

    @Transactional(readOnly = true)
    public List<WorkspaceInvitationView> workspaceInvitations(Account actor, Long workspaceId) {
        requireOwner(actor, workspaceId);
        return invitations.findByWorkspace_IdAndStatusAndExpiresAtAfterOrderByCreatedAtDesc(
                        workspaceId, WorkspaceInvitationStatus.PENDING, Instant.now())
                .stream().map(WorkspaceInvitationView::from).toList();
    }

    @Transactional
    public void acceptInvitation(Account invitee, Long invitationId) {
        WorkspaceInvitation invitation = pendingInvitationForInvitee(invitee, invitationId);
        Workspace workspace = invitation.getWorkspace();
        if (members.findByWorkspace_IdAndAccount_Id(workspace.getId(), invitee.getId()).isPresent()) {
            throw ApiException.conflict("You are already a workspace member.");
        }
        Instant now = Instant.now();
        members.save(new WorkspaceMember(workspace, invitee, invitation.getRole()));
        invitation.respond(WorkspaceInvitationStatus.ACCEPTED, now);
        recordActivity(invitee, workspace, "accepted the invitation to \"" + workspace.getName() + "\"");
    }

    @Transactional
    public void declineInvitation(Account invitee, Long invitationId) {
        WorkspaceInvitation invitation = pendingInvitationForInvitee(invitee, invitationId);
        Instant now = Instant.now();
        invitation.respond(WorkspaceInvitationStatus.DECLINED, now);
        recordActivity(invitee, invitation.getWorkspace(),
                "declined the invitation to \"" + invitation.getWorkspace().getName() + "\"");
    }

    @Transactional
    public void cancelInvitation(Account actor, Long workspaceId, Long invitationId) {
        Workspace workspace = requireOwnerForUpdate(actor, workspaceId);
        WorkspaceInvitation invitation = invitations.findForWorkspaceUpdate(invitationId, workspaceId)
                .orElseThrow(ApiException::notFound);
        if (invitation.getStatus() != WorkspaceInvitationStatus.PENDING
                || !invitation.getExpiresAt().isAfter(Instant.now())) {
            throw ApiException.conflict("That invitation is no longer pending.");
        }
        invitation.respond(WorkspaceInvitationStatus.CANCELLED, Instant.now());
        recordActivity(actor, workspace, "cancelled " + invitation.getInvitee().getUsername() + "'s invitation");
    }

    @Transactional(readOnly = true)
    public List<WorkspaceActivityView> activity(Account viewer, Long workspaceId) {
        requireMember(viewer, workspaceId);
        return activity.findTop50ByWorkspace_IdOrderByCreatedAtDescIdDesc(workspaceId).stream()
                .map(WorkspaceActivityView::from)
                .toList();
    }

    @Transactional
    public void recordSnippetActivity(Account actor, Workspace workspace, String action, String title) {
        recordActivity(actor, workspace, action + " snippet \"" + title + "\"");
    }

    @Transactional
    public WorkspaceMemberView updateMember(
            Account actor, Long workspaceId, Long accountId, WorkspaceRequests.Member request) {
        requireOwnerForUpdate(actor, workspaceId);
        if (request.role() == WorkspaceRole.OWNER) {
            throw ApiException.badRequest("Use ownership transfer to assign an owner.");
        }
        WorkspaceMember member = members.findByWorkspace_IdAndAccount_Id(workspaceId, accountId)
                .orElseThrow(ApiException::notFound);
        if (member.getRole() == WorkspaceRole.OWNER) {
            throw ApiException.badRequest("Transfer workspace ownership before changing the owner's role.");
        }
        if (member.getRole() != request.role()) {
            recordActivity(actor, member.getWorkspace(), "changed " + member.getAccount().getUsername()
                    + "'s role to " + request.role().name().toLowerCase(java.util.Locale.ROOT));
        }
        member.setRole(request.role());
        return WorkspaceMemberView.from(member);
    }

    @Transactional
    public void removeMember(Account actor, Long workspaceId, Long accountId) {
        requireOwnerForUpdate(actor, workspaceId);
        WorkspaceMember member = members.findByWorkspace_IdAndAccount_Id(workspaceId, accountId)
                .orElseThrow(ApiException::notFound);
        if (member.getRole() == WorkspaceRole.OWNER) {
            throw ApiException.badRequest("Transfer workspace ownership before removing its owner.");
        }
        recordActivity(actor, member.getWorkspace(), "removed " + member.getAccount().getUsername());
        members.delete(member);
    }

    @Transactional
    public void transferOwnership(Account actor, Long workspaceId, Long newOwnerId) {
        Workspace workspace = requireOwnerForUpdate(actor, workspaceId);
        WorkspaceMember next = members.findByWorkspace_IdAndAccount_Id(workspaceId, newOwnerId)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "The new owner must already be a workspace member."));
        WorkspaceMember current = members.findByWorkspace_IdAndAccount_Id(workspaceId, actor.getId())
                .orElseThrow(() -> new IllegalStateException("Workspace owner membership is missing."));
        current.setRole(WorkspaceRole.EDITOR);
        next.setRole(WorkspaceRole.OWNER);
        workspace.transferOwnership(next.getAccount());
        recordActivity(actor, workspace, "transferred ownership to " + next.getAccount().getUsername());
    }

    @Transactional
    public void delete(Account actor, Long workspaceId) {
        workspaces.delete(requireOwnerForUpdate(actor, workspaceId));
    }

    @Transactional(readOnly = true)
    public Workspace requireMember(Account account, Long workspaceId) {
        WorkspaceMember member = members.findByWorkspace_IdAndAccount_Id(workspaceId, account.getId())
                .orElseThrow(() -> ApiException.notFound("Workspace not found."));
        return member.getWorkspace();
    }

    @Transactional(readOnly = true)
    public Workspace requireEditor(Account account, Long workspaceId) {
        WorkspaceMember member = members.findByWorkspace_IdAndAccount_Id(workspaceId, account.getId())
                .orElseThrow(() -> ApiException.notFound("Workspace not found."));
        if (member.getRole() == WorkspaceRole.VIEWER) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Editor access is required for this workspace.");
        }
        return member.getWorkspace();
    }

    private Workspace requireOwner(Account account, Long workspaceId) {
        Workspace workspace = workspaces.findById(workspaceId)
                .orElseThrow(() -> ApiException.notFound("Workspace not found."));
        if (!workspace.getOwner().getId().equals(account.getId())) {
            throw ApiException.notFound("Workspace not found.");
        }
        return workspace;
    }

    private Workspace requireOwnerForUpdate(Account account, Long workspaceId) {
        Workspace workspace = workspaces.findByIdForUpdate(workspaceId)
                .orElseThrow(() -> ApiException.notFound("Workspace not found."));
        if (!workspace.getOwner().getId().equals(account.getId())) {
            throw ApiException.notFound("Workspace not found.");
        }
        return workspace;
    }

    private WorkspaceInvitation pendingInvitationForInvitee(Account invitee, Long invitationId) {
        WorkspaceInvitation invitation = invitations.findForInviteeUpdate(invitationId, invitee.getId())
                .orElseThrow(ApiException::notFound);
        if (invitation.getStatus() != WorkspaceInvitationStatus.PENDING) {
            throw ApiException.conflict("That invitation is no longer pending.");
        }
        if (!invitation.getExpiresAt().isAfter(Instant.now())) {
            throw ApiException.conflict("That invitation has expired.");
        }
        return invitation;
    }

    private void recordActivity(Account actor, Workspace workspace, String details) {
        activity.save(new WorkspaceActivity(workspace, actor, details, Instant.now()));
    }
}
