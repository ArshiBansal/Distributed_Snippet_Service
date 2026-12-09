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
    @Query(value = """
        select s.* from snippets s
        where s.visibility = 'PUBLIC'
          and (s.expires_at is null or s.expires_at > :now)
          and (cast(:query as text) = '' or s.search_vector @@ plainto_tsquery('simple', :query)
               or exists (select 1 from snippet_tags st where st.snippet_id = s.id
                          and strpos(st.tag, lower(:query)) > 0))
        order by s.created_at desc
        """, countQuery = """
        select count(*) from snippets s
        where s.visibility = 'PUBLIC'
          and (s.expires_at is null or s.expires_at > :now)
          and (cast(:query as text) = '' or s.search_vector @@ plainto_tsquery('simple', :query)
               or exists (select 1 from snippet_tags st where st.snippet_id = s.id
                          and strpos(st.tag, lower(:query)) > 0))
        """, nativeQuery = true)
    Page<Snippet> searchPublic(@Param("query") String query, @Param("now") Instant now, Pageable pageable);

    @Query(value = """
        select s.* from snippets s
        where s.owner_id = :ownerId
          and (s.expires_at is null or s.expires_at > :now)
          and (cast(:query as text) = '' or s.search_vector @@ plainto_tsquery('simple', :query)
               or exists (select 1 from snippet_tags st where st.snippet_id = s.id
                          and strpos(st.tag, lower(:query)) > 0))
        order by s.updated_at desc
        """, countQuery = """
        select count(*) from snippets s
        where s.owner_id = :ownerId
          and (s.expires_at is null or s.expires_at > :now)
          and (cast(:query as text) = '' or s.search_vector @@ plainto_tsquery('simple', :query)
               or exists (select 1 from snippet_tags st where st.snippet_id = s.id
                          and strpos(st.tag, lower(:query)) > 0))
        """, nativeQuery = true)
    Page<Snippet> searchOwned(@Param("ownerId") Long ownerId, @Param("query") String query,
                              @Param("now") Instant now, Pageable pageable);

    Optional<Snippet> findByIdAndOwner(String id, Account owner);

    boolean existsByVisibilityAndExpiresAtNotNullAndExpiresAtAfter(Visibility visibility, Instant now);
}
