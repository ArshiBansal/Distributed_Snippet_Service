package com.distributedsnippetservice.snippet;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SnippetVersionRepository extends JpaRepository<SnippetVersion, Long> {
    List<SnippetVersion> findBySnippet_IdOrderByVersionNumberDesc(String snippetId);
    java.util.Optional<SnippetVersion> findBySnippet_IdAndVersionNumber(String snippetId, int versionNumber);
}
