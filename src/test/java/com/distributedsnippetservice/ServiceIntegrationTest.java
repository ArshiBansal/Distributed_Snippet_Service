package com.distributedsnippetservice;

import com.distributedsnippetservice.account.Account;
import com.distributedsnippetservice.account.AccountRepository;
import com.distributedsnippetservice.account.AuthResponse;
import com.distributedsnippetservice.account.AuthRequests;
import com.distributedsnippetservice.account.AuthService;
import com.distributedsnippetservice.common.ApiException;
import com.distributedsnippetservice.snippet.ExpiredSnippetCleanup;
import com.distributedsnippetservice.snippet.SnippetFavoriteRepository;
import com.distributedsnippetservice.snippet.SnippetRequest;
import com.distributedsnippetservice.snippet.SnippetService;
import com.distributedsnippetservice.snippet.SnippetVersionRepository;
import com.distributedsnippetservice.snippet.SnippetView;
import com.distributedsnippetservice.workspace.WorkspaceRequests;
import com.distributedsnippetservice.workspace.WorkspaceRole;
import com.distributedsnippetservice.workspace.WorkspaceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(properties = "app.cleanup.interval=PT1H")
@EnabledIfEnvironmentVariable(named = "RUN_INTEGRATION_TESTS", matches = "true")
class ServiceIntegrationTest {
    @Autowired private AccountRepository accounts;
    @Autowired private AuthService auth;
    @Autowired private SnippetService snippets;
    @Autowired private SnippetVersionRepository versions;
    @Autowired private SnippetFavoriteRepository favorites;
    @Autowired private ExpiredSnippetCleanup cleanup;
    @Autowired private WorkspaceService workspaces;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JdbcTemplate jdbc;

    private Account owner;
    private Account editor;
    private Account viewer;
    private Account outsider;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        owner = account("owner" + suffix);
        editor = account("editor" + suffix);
        viewer = account("viewer" + suffix);
        outsider = account("outside" + suffix);
    }

    @Test
    void postgresCleanupDeletesExpiredSnippetAndCascadesVersionsFavoritesAndTags() {
        SnippetView created = snippets.create(owner, snippetRequest(List.of("integration")));
        SnippetView active = snippets.create(owner, snippetRequest(List.of()));
        snippets.setFavorite(created.id(), viewer, null, true);
        jdbc.update("update snippets set expires_at = ? where id = ?",
                Timestamp.from(Instant.now().minusSeconds(1)), created.id());

        cleanup.deleteExpiredSnippets();

        assertTrue(versions.findBySnippet_IdOrderByVersionNumberDesc(created.id()).isEmpty());
        assertTrue(favorites.findByAccount_IdAndSnippet_Id(viewer.getId(), created.id()).isEmpty());
        assertEquals(0, jdbc.queryForObject("select count(*) from snippets where id = ?",
                Integer.class, created.id()));
        assertEquals(0, jdbc.queryForObject("select count(*) from snippet_tags where snippet_id = ?",
                Integer.class, created.id()));
        assertFalse(versions.findBySnippet_IdOrderByVersionNumberDesc(active.id()).isEmpty());
    }

    @Test
    void redisSessionsAndWorkspaceRolesUseTheRealBackingServices() {
        AuthResponse session = auth.register(new AuthRequests.Credentials(
                "session" + UUID.randomUUID().toString().replace("-", "").substring(0, 12), "a-secure-password"));
        AuthResponse secondSession = auth.login(new AuthRequests.Credentials(
                session.user().username(), "a-secure-password"));
        assertNotNull(auth.getSessionAccount(session.token()));
        auth.revokeAllSessions(accounts.findById(session.user().id()).orElseThrow());
        assertNull(auth.getSessionAccount(session.token()));
        assertNull(auth.getSessionAccount(secondSession.token()));

        var workspace = workspaces.create(owner, new WorkspaceRequests.Create("Integration workspace"));
        workspaces.invite(owner, workspace.id(), new WorkspaceRequests.Member(editor.getUsername(), WorkspaceRole.EDITOR));
        workspaces.invite(owner, workspace.id(), new WorkspaceRequests.Member(viewer.getUsername(), WorkspaceRole.VIEWER));
        SnippetView snippet = snippets.createInWorkspace(editor, workspace.id(), snippetRequest(List.of()));

        assertFalse(snippets.searchPublic("", 1, 50).items().stream()
                .anyMatch(item -> item.id().equals(snippet.id())));
        assertEquals(snippet.content(), snippets.get(snippet.id(), viewer, null).content());
        assertThrows(ApiException.class, () -> snippets.get(snippet.id(), outsider, null));
        assertThrows(ApiException.class, () -> snippets.update(
                snippet.id(), viewer, snippetRequest(List.of())));
        assertTrue(snippets.update(snippet.id(), editor, snippetRequest(List.of())).isOwner());
        assertThrows(ApiException.class, () -> auth.deleteAccount(owner, "a-secure-password"));
        workspaces.transferOwnership(owner, workspace.id(), editor.getId());
        auth.deleteAccount(owner, "a-secure-password");
        assertEquals(snippet.content(), snippets.get(snippet.id(), editor, null).content());
    }

    private Account account(String username) {
        return accounts.saveAndFlush(new Account(username, passwordEncoder.encode("a-secure-password")));
    }

    private static SnippetRequest snippetRequest(List<String> tags) {
        return new SnippetRequest(
                "Integration snippet", "content", "plaintext", "PUBLIC", null,
                null, false, false, tags);
    }
}
