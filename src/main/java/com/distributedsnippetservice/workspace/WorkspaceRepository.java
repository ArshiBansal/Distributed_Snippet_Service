package com.distributedsnippetservice.workspace;

import com.distributedsnippetservice.account.Account;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface WorkspaceRepository extends JpaRepository<Workspace, Long> {
    @Query("select m.workspace from WorkspaceMember m where m.account.id = :accountId order by m.workspace.name")
    List<Workspace> findAllForAccount(@Param("accountId") Long accountId);

    Optional<Workspace> findByIdAndOwner(Long id, Account owner);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select w from Workspace w where w.id = :workspaceId")
    Optional<Workspace> findByIdForUpdate(@Param("workspaceId") Long workspaceId);
}
