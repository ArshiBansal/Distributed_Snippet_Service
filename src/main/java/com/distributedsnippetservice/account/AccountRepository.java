package com.distributedsnippetservice.account;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface AccountRepository extends JpaRepository<Account, Long> {
    Optional<Account> findByUsernameIgnoreCase(String username);
    boolean existsByUsernameIgnoreCase(String username);

    @Query(value = "select count(*) from workspaces where owner_id = :accountId", nativeQuery = true)
    long countOwnedWorkspaces(@Param("accountId") Long accountId);
}
