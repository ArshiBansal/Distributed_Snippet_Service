package com.distributedsnippetservice.snippet;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

public interface SnippetFavoriteRepository extends JpaRepository<SnippetFavorite, Long> {
    Optional<SnippetFavorite> findByAccount_IdAndSnippet_Id(Long accountId, String snippetId);

    void deleteByAccount_IdAndSnippet_Id(Long accountId, String snippetId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "update snippet_favorites set snippet_id = :newId where snippet_id = :oldId",
            nativeQuery = true)
    void moveFavorites(@Param("oldId") String oldId, @Param("newId") String newId);

    @Query(value = """
        select f.snippet from SnippetFavorite f
        where f.account.id = :accountId
          and ((f.snippet.workspace is not null and exists (
                   select m.id from WorkspaceMember m
                   where m.workspace = f.snippet.workspace and m.account.id = :accountId))
               or (f.snippet.workspace is null
                   and (f.snippet.visibility <> com.distributedsnippetservice.snippet.Visibility.PRIVATE
                        or f.snippet.owner.id = :accountId)))
          and (f.snippet.expiresAt is null or f.snippet.expiresAt > :now)
          and (:query = '' or lower(f.snippet.title) like concat(concat('%', lower(:query)), '%') escape '!'
               or lower(f.snippet.content) like concat(concat('%', lower(:query)), '%') escape '!'
               or exists (select tag from Snippet tagged join tagged.tags tag
                          where tagged.id = f.snippet.id and lower(tag) like concat(concat('%', lower(:query)), '%') escape '!'))
        order by f.createdAt desc
        """, countQuery = """
        select count(f) from SnippetFavorite f
        where f.account.id = :accountId
          and ((f.snippet.workspace is not null and exists (
                   select m.id from WorkspaceMember m
                   where m.workspace = f.snippet.workspace and m.account.id = :accountId))
               or (f.snippet.workspace is null
                   and (f.snippet.visibility <> com.distributedsnippetservice.snippet.Visibility.PRIVATE
                        or f.snippet.owner.id = :accountId)))
          and (f.snippet.expiresAt is null or f.snippet.expiresAt > :now)
          and (:query = '' or lower(f.snippet.title) like concat(concat('%', lower(:query)), '%') escape '!'
               or lower(f.snippet.content) like concat(concat('%', lower(:query)), '%') escape '!'
               or exists (select tag from Snippet tagged join tagged.tags tag
                          where tagged.id = f.snippet.id and lower(tag) like concat(concat('%', lower(:query)), '%') escape '!'))
        """)
    Page<Snippet> findVisibleFavorites(@Param("accountId") Long accountId,
                                       @Param("now") Instant now,
                                       @Param("query") String query,
                                       Pageable pageable);
}
