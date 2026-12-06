package com.distributedsnippetservice.snippet;

import com.distributedsnippetservice.account.Account;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

public interface SnippetRepository extends JpaRepository<Snippet, String> {
    @Query("""
        select s from Snippet s
        where s.visibility = com.distributedsnippetservice.snippet.Visibility.PUBLIC
          and (s.expiresAt is null or s.expiresAt > :now)
          and (:query = '' or lower(s.title) like lower(concat('%', :query, '%')) escape '!'
               or lower(s.content) like lower(concat('%', :query, '%')) escape '!'
               or lower(s.language) like lower(concat('%', :query, '%')) escape '!')
        """)
    Page<Snippet> searchPublic(@Param("query") String query, @Param("now") Instant now, Pageable pageable);

    @Query("""
        select s from Snippet s
        where s.owner = :owner
          and (s.expiresAt is null or s.expiresAt > :now)
          and (:query = '' or lower(s.title) like lower(concat('%', :query, '%')) escape '!'
               or lower(s.content) like lower(concat('%', :query, '%')) escape '!'
               or lower(s.language) like lower(concat('%', :query, '%')) escape '!')
        """)
    Page<Snippet> searchOwned(@Param("owner") Account owner, @Param("query") String query,
                              @Param("now") Instant now, Pageable pageable);

    Optional<Snippet> findByIdAndOwner(String id, Account owner);

    boolean existsByVisibilityAndExpiresAtNotNullAndExpiresAtAfter(Visibility visibility, Instant now);
}
