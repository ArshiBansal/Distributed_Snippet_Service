package com.distributedsnippetservice.workspace;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface WorkspaceInvitationRepository extends JpaRepository<WorkspaceInvitation, Long> {
    List<WorkspaceInvitation> findTop100ByInvitee_IdAndStatusAndExpiresAtAfterOrderByCreatedAtDesc(
            Long inviteeId, WorkspaceInvitationStatus status, Instant now);

    List<WorkspaceInvitation> findByWorkspace_IdAndStatusAndExpiresAtAfterOrderByCreatedAtDesc(
            Long workspaceId, WorkspaceInvitationStatus status, Instant now);

    boolean existsByWorkspace_IdAndInvitee_IdAndStatusAndExpiresAtAfter(
            Long workspaceId, Long inviteeId, WorkspaceInvitationStatus status, Instant now);

    @Modifying
    @Query("""
        update WorkspaceInvitation i set i.status = :expired
        where i.workspace.id = :workspaceId and i.invitee.id = :inviteeId
          and i.status = :pending and i.expiresAt <= :now
        """)
    int expireOldPending(
            @Param("workspaceId") Long workspaceId,
            @Param("inviteeId") Long inviteeId,
            @Param("pending") WorkspaceInvitationStatus pending,
            @Param("expired") WorkspaceInvitationStatus expired,
            @Param("now") Instant now);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        select i from WorkspaceInvitation i
        join fetch i.workspace
        where i.id = :invitationId and i.invitee.id = :inviteeId
        """)
    Optional<WorkspaceInvitation> findForInviteeUpdate(
            @Param("invitationId") Long invitationId, @Param("inviteeId") Long inviteeId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        select i from WorkspaceInvitation i
        join fetch i.workspace
        where i.id = :invitationId and i.workspace.id = :workspaceId
        """)
    Optional<WorkspaceInvitation> findForWorkspaceUpdate(
            @Param("invitationId") Long invitationId, @Param("workspaceId") Long workspaceId);
}
