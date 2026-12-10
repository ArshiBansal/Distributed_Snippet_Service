package com.distributedsnippetservice.workspace;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface WorkspaceMemberRepository extends JpaRepository<WorkspaceMember, Long> {
    Optional<WorkspaceMember> findByWorkspace_IdAndAccount_Id(Long workspaceId, Long accountId);

    Optional<WorkspaceMember> findByWorkspace_IdAndAccount_UsernameIgnoreCase(Long workspaceId, String username);

    List<WorkspaceMember> findByWorkspace_IdOrderByRoleAscAccount_UsernameAsc(Long workspaceId);

    @Query("""
        select m.role from WorkspaceMember m
        where m.workspace.id = :workspaceId and m.account.id = :accountId
        """)
    Optional<WorkspaceRole> findRole(@Param("workspaceId") Long workspaceId, @Param("accountId") Long accountId);
}
