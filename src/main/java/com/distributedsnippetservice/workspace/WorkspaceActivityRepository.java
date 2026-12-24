package com.distributedsnippetservice.workspace;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface WorkspaceActivityRepository extends JpaRepository<WorkspaceActivity, Long> {
    List<WorkspaceActivity> findTop50ByWorkspace_IdOrderByCreatedAtDescIdDesc(Long workspaceId);
}
