package com.distributedsnippetservice.workspace;

import com.distributedsnippetservice.account.Account;
import com.distributedsnippetservice.account.AccountRepository;
import com.distributedsnippetservice.common.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class WorkspaceService {
    private final WorkspaceRepository workspaces;
    private final WorkspaceMemberRepository members;
    private final AccountRepository accounts;

    public WorkspaceService(
            WorkspaceRepository workspaces, WorkspaceMemberRepository members, AccountRepository accounts) {
        this.workspaces = workspaces;
        this.members = members;
        this.accounts = accounts;
    }

    @Transactional
    public WorkspaceView create(Account owner, WorkspaceRequests.Create request) {
        String name = request.name().trim();
        if (name.isEmpty()) {
            throw ApiException.badRequest("Workspace name is required.");
        }
        Workspace workspace = workspaces.save(new Workspace(name, owner));
        members.save(new WorkspaceMember(workspace, owner, WorkspaceRole.OWNER));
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
    public WorkspaceMemberView invite(Account actor, Long workspaceId, WorkspaceRequests.Member request) {
        Workspace workspace = requireOwner(actor, workspaceId);
        if (request.role() == WorkspaceRole.OWNER) {
            throw ApiException.badRequest("Use ownership transfer to assign an owner.");
        }
        Account invitee = accounts.findByUsernameIgnoreCase(request.username().trim())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Account not found."));
        if (members.findByWorkspace_IdAndAccount_Id(workspaceId, invitee.getId()).isPresent()) {
            throw ApiException.conflict("That account is already a workspace member.");
        }
        return WorkspaceMemberView.from(members.save(new WorkspaceMember(workspace, invitee, request.role())));
    }

    @Transactional
    public WorkspaceMemberView updateMember(
            Account actor, Long workspaceId, Long accountId, WorkspaceRequests.Member request) {
        requireOwner(actor, workspaceId);
        if (request.role() == WorkspaceRole.OWNER) {
            throw ApiException.badRequest("Use ownership transfer to assign an owner.");
        }
        WorkspaceMember member = members.findByWorkspace_IdAndAccount_Id(workspaceId, accountId)
                .orElseThrow(ApiException::notFound);
        if (member.getRole() == WorkspaceRole.OWNER) {
            throw ApiException.badRequest("Transfer workspace ownership before changing the owner's role.");
        }
        member.setRole(request.role());
        return WorkspaceMemberView.from(member);
    }

    @Transactional
    public void removeMember(Account actor, Long workspaceId, Long accountId) {
        requireOwner(actor, workspaceId);
        WorkspaceMember member = members.findByWorkspace_IdAndAccount_Id(workspaceId, accountId)
                .orElseThrow(ApiException::notFound);
        if (member.getRole() == WorkspaceRole.OWNER) {
            throw ApiException.badRequest("Transfer workspace ownership before removing its owner.");
        }
        members.delete(member);
    }

    @Transactional
    public void transferOwnership(Account actor, Long workspaceId, Long newOwnerId) {
        Workspace workspace = requireOwner(actor, workspaceId);
        WorkspaceMember next = members.findByWorkspace_IdAndAccount_Id(workspaceId, newOwnerId)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "The new owner must already be a workspace member."));
        WorkspaceMember current = members.findByWorkspace_IdAndAccount_Id(workspaceId, actor.getId())
                .orElseThrow(() -> new IllegalStateException("Workspace owner membership is missing."));
        current.setRole(WorkspaceRole.EDITOR);
        next.setRole(WorkspaceRole.OWNER);
        workspace.transferOwnership(next.getAccount());
    }

    @Transactional
    public void delete(Account actor, Long workspaceId) {
        workspaces.delete(requireOwner(actor, workspaceId));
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
}
