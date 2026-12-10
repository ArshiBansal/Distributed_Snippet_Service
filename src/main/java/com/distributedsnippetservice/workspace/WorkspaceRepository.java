package com.distributedsnippetservice.workspace;

import com.distributedsnippetservice.account.Account;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface WorkspaceRepository extends JpaRepository<Workspace, Long> {
    @Query("select m.workspace from WorkspaceMember m where m.account.id = :accountId order by m.workspace.name")
    List<Workspace> findAllForAccount(@Param("accountId") Long accountId);

    Optional<Workspace> findByIdAndOwner(Long id, Account owner);
}
