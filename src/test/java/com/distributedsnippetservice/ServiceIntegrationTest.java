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
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(properties = "app.cleanup.interval=PT1H")
@AutoConfigureMockMvc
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
    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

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
        var editorInvitation = workspaces.invite(owner, workspace.id(),
                new WorkspaceRequests.Member(editor.getUsername(), WorkspaceRole.EDITOR));
        var viewerInvitation = workspaces.invite(owner, workspace.id(),
                new WorkspaceRequests.Member(viewer.getUsername(), WorkspaceRole.VIEWER));
        assertThrows(ApiException.class, () -> workspaces.invite(owner, workspace.id(),
                new WorkspaceRequests.Member(editor.getUsername(), WorkspaceRole.EDITOR)));
        assertThrows(ApiException.class, () -> workspaces.acceptInvitation(outsider, editorInvitation.id()));
        assertThrows(ApiException.class, () -> snippets.searchWorkspace(editor, workspace.id(), "", 1, 50));
        workspaces.acceptInvitation(editor, editorInvitation.id());
        workspaces.acceptInvitation(viewer, viewerInvitation.id());
        SnippetView snippet = snippets.createInWorkspace(editor, workspace.id(), workspaceSnippetRequest());

        assertFalse(snippets.searchPublic("", 1, 50).items().stream()
                .anyMatch(item -> item.id().equals(snippet.id())));
        assertEquals(snippet.content(), snippets.get(snippet.id(), viewer, null).content());
        assertThrows(ApiException.class, () -> snippets.get(snippet.id(), outsider, null));
        assertThrows(ApiException.class, () -> snippets.update(
                snippet.id(), viewer, workspaceSnippetRequest()));
        assertTrue(snippets.update(snippet.id(), editor, workspaceSnippetRequest()).isOwner());
        assertThrows(ApiException.class, () -> auth.deleteAccount(owner, "a-secure-password"));
        workspaces.transferOwnership(owner, workspace.id(), editor.getId());
        auth.deleteAccount(owner, "a-secure-password");
        assertEquals(snippet.content(), snippets.get(snippet.id(), editor, null).content());
    }

    @Test
    void concurrentOwnershipTransfersKeepWorkspaceAndMemberOwnershipConsistent() throws Exception {
        var workspace = workspaces.create(owner, new WorkspaceRequests.Create("Concurrent transfer workspace"));
        var editorInvitation = workspaces.invite(owner, workspace.id(),
                new WorkspaceRequests.Member(editor.getUsername(), WorkspaceRole.EDITOR));
        var viewerInvitation = workspaces.invite(owner, workspace.id(),
                new WorkspaceRequests.Member(viewer.getUsername(), WorkspaceRole.EDITOR));
        workspaces.acceptInvitation(editor, editorInvitation.id());
        workspaces.acceptInvitation(viewer, viewerInvitation.id());

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<Boolean> editorTransfer = executor.submit(() -> {
                ready.countDown();
                start.await();
                return attemptOwnershipTransfer(owner, workspace.id(), editor.getId());
            });
            Future<Boolean> viewerTransfer = executor.submit(() -> {
                ready.countDown();
                start.await();
                return attemptOwnershipTransfer(owner, workspace.id(), viewer.getId());
            });

            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            boolean editorBecameOwner = editorTransfer.get(10, TimeUnit.SECONDS);
            boolean viewerBecameOwner = viewerTransfer.get(10, TimeUnit.SECONDS);

            assertTrue(editorBecameOwner ^ viewerBecameOwner);
            assertEquals(editorBecameOwner, workspaces.list(editor).get(0).owned());
            assertEquals(viewerBecameOwner, workspaces.list(viewer).get(0).owned());
            assertFalse(workspaces.list(owner).get(0).owned());
            var resultingMembers = workspaces.members(owner, workspace.id());
            assertEquals(WorkspaceRole.EDITOR, resultingMembers.stream()
                    .filter(member -> member.accountId().equals(owner.getId()))
                    .findFirst().orElseThrow().role());
            assertEquals(editorBecameOwner ? WorkspaceRole.OWNER : WorkspaceRole.EDITOR,
                    resultingMembers.stream().filter(member -> member.accountId().equals(editor.getId()))
                            .findFirst().orElseThrow().role());
            assertEquals(viewerBecameOwner ? WorkspaceRole.OWNER : WorkspaceRole.EDITOR,
                    resultingMembers.stream().filter(member -> member.accountId().equals(viewer.getId()))
                            .findFirst().orElseThrow().role());
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void concurrentOwnerMutationsAndOwnershipTransfersSerialize() throws Exception {
        Long updateWorkspaceId = createWorkspaceWithEditor("Concurrent member update workspace");
        boolean[] updateResult = runConcurrently(
                () -> attemptApiOperation(() -> workspaces.updateMember(owner, updateWorkspaceId, editor.getId(),
                        new WorkspaceRequests.Member(editor.getUsername(), WorkspaceRole.VIEWER))),
                () -> attemptOwnershipTransfer(owner, updateWorkspaceId, editor.getId()));

        assertTrue(updateResult[1]);
        assertTrue(ownsWorkspace(editor, updateWorkspaceId));
        assertEquals(WorkspaceRole.EDITOR, roleOf(owner, updateWorkspaceId, owner.getId()));
        assertEquals(WorkspaceRole.OWNER, roleOf(owner, updateWorkspaceId, editor.getId()));

        Long removeWorkspaceId = createWorkspaceWithEditor("Concurrent member removal workspace");
        boolean[] removeResult = runConcurrently(
                () -> attemptApiOperation(() -> workspaces.removeMember(owner, removeWorkspaceId, editor.getId())),
                () -> attemptOwnershipTransfer(owner, removeWorkspaceId, editor.getId()));

        assertTrue(removeResult[0] ^ removeResult[1]);
        if (removeResult[1]) {
            assertTrue(ownsWorkspace(editor, removeWorkspaceId));
            assertEquals(WorkspaceRole.OWNER, roleOf(owner, removeWorkspaceId, editor.getId()));
        } else {
            assertTrue(ownsWorkspace(owner, removeWorkspaceId));
            assertTrue(workspaces.members(owner, removeWorkspaceId).stream()
                    .noneMatch(member -> member.accountId().equals(editor.getId())));
        }

        Long deleteWorkspaceId = createWorkspaceWithEditor("Concurrent workspace deletion");
        boolean[] deleteResult = runConcurrently(
                () -> attemptApiOperation(() -> workspaces.delete(owner, deleteWorkspaceId)),
                () -> attemptOwnershipTransfer(owner, deleteWorkspaceId, editor.getId()));

        assertTrue(deleteResult[0] ^ deleteResult[1]);
        if (deleteResult[0]) {
            assertFalse(hasWorkspace(owner, deleteWorkspaceId));
            assertFalse(hasWorkspace(editor, deleteWorkspaceId));
        } else {
            assertTrue(ownsWorkspace(editor, deleteWorkspaceId));
            assertEquals(WorkspaceRole.OWNER, roleOf(owner, deleteWorkspaceId, editor.getId()));
        }
    }

    @Test
    void httpEndpointsEnforceAuthenticationAndWorkspaceRoles() throws Exception {
        String ownerToken = auth.login(credentials(owner)).token();
        String editorToken = auth.login(credentials(editor)).token();
        String viewerToken = auth.login(credentials(viewer)).token();
        String outsiderToken = auth.login(credentials(outsider)).token();

        var workspace = workspaces.create(owner, new WorkspaceRequests.Create("HTTP authorization workspace"));
        var editorInvitation = workspaces.invite(owner, workspace.id(),
                new WorkspaceRequests.Member(editor.getUsername(), WorkspaceRole.EDITOR));
        var viewerInvitation = workspaces.invite(owner, workspace.id(),
                new WorkspaceRequests.Member(viewer.getUsername(), WorkspaceRole.VIEWER));
        mockMvc.perform(post("/api/workspaces/{id}/invitations", workspace.id())
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new WorkspaceRequests.Member(outsider.getUsername(), WorkspaceRole.VIEWER))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("VIEWER"));
        mockMvc.perform(get("/api/workspaces/invitations")
                        .header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].workspaceName").value("HTTP authorization workspace"));
        mockMvc.perform(get("/api/workspaces/{id}/snippets", workspace.id())
                        .header("Authorization", "Bearer " + editorToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/workspaces/invitations/{id}/accept", editorInvitation.id())
                        .header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/workspaces/{id}/invitations", workspace.id())
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].inviteeUsername", hasItem(editor.getUsername())));
        mockMvc.perform(get("/api/workspaces/{id}/invitations", workspace.id())
                        .header("Authorization", "Bearer " + editorToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/workspaces/{workspaceId}/invitations/{invitationId}",
                                workspace.id(), editorInvitation.id())
                        .header("Authorization", "Bearer " + editorToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/workspaces/invitations/{id}/accept", editorInvitation.id())
                        .header("Authorization", "Bearer " + editorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value(true));
        mockMvc.perform(post("/api/workspaces/invitations/{id}/accept", viewerInvitation.id())
                        .header("Authorization", "Bearer " + viewerToken))
                .andExpect(status().isOk());
        SnippetView snippet = snippets.createInWorkspace(editor, workspace.id(), workspaceSnippetRequest());
        String requestBody = objectMapper.writeValueAsString(workspaceSnippetRequest());

        mockMvc.perform(get("/api/snippets/mine"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/workspaces/{id}/snippets", workspace.id())
                        .header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/snippets/{id}", snippet.id())
                        .header("Authorization", "Bearer " + viewerToken))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/snippets/{id}", snippet.id())
                        .header("Authorization", "Bearer " + viewerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/workspaces/{id}/snippets", workspace.id())
                        .header("Authorization", "Bearer " + viewerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/snippets/{id}", snippet.id())
                        .header("Authorization", "Bearer " + editorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SnippetRequest(
                                "Updated integration snippet", "updated content", "plaintext", "PRIVATE",
                                null, null, true, false, List.of()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").value("updated content"));
        mockMvc.perform(get("/api/workspaces/{id}/snippets", workspace.id())
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/workspaces/{id}/activity", workspace.id())
                        .header("Authorization", "Bearer " + editorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].actorUsername").value(editor.getUsername()))
                .andExpect(jsonPath("$[0].details").value("updated snippet \"Updated integration snippet\""));
        mockMvc.perform(get("/api/workspaces/{id}/activity", workspace.id())
                        .header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void expiredWorkspaceInvitationsDisappearFromBothInboxesAndCannotBeAccepted() throws Exception {
        String ownerToken = auth.login(credentials(owner)).token();
        String editorToken = auth.login(credentials(editor)).token();
        var workspace = workspaces.create(owner, new WorkspaceRequests.Create("Expiring invitation workspace"));
        var invitation = workspaces.invite(owner, workspace.id(),
                new WorkspaceRequests.Member(editor.getUsername(), WorkspaceRole.EDITOR));

        assertEquals(1, workspaces.pendingInvitations(editor).size());
        jdbc.update("update workspace_invitations set expires_at = ? where id = ?",
                Timestamp.from(Instant.now().minusSeconds(1)), invitation.id());

        assertTrue(workspaces.pendingInvitations(editor).isEmpty());
        assertTrue(workspaces.workspaceInvitations(owner, workspace.id()).isEmpty());
        assertThrows(ApiException.class, () -> workspaces.acceptInvitation(editor, invitation.id()));
        var declinedInvitation = workspaces.invite(owner, workspace.id(),
                new WorkspaceRequests.Member(outsider.getUsername(), WorkspaceRole.VIEWER));
        workspaces.declineInvitation(outsider, declinedInvitation.id());
        assertThrows(ApiException.class, () -> workspaces.acceptInvitation(outsider, declinedInvitation.id()));
        var cancelledInvitation = workspaces.invite(owner, workspace.id(),
                new WorkspaceRequests.Member(outsider.getUsername(), WorkspaceRole.EDITOR));
        workspaces.cancelInvitation(owner, workspace.id(), cancelledInvitation.id());
        assertThrows(ApiException.class, () -> workspaces.acceptInvitation(outsider, cancelledInvitation.id()));
        mockMvc.perform(get("/api/workspaces/invitations").header("Authorization", "Bearer " + editorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
        mockMvc.perform(post("/api/workspaces/invitations/{id}/accept", invitation.id())
                        .header("Authorization", "Bearer " + editorToken))
                .andExpect(status().isConflict());
        mockMvc.perform(get("/api/workspaces/{id}/invitations", workspace.id())
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
    }

    private static AuthRequests.Credentials credentials(Account account) {
        return new AuthRequests.Credentials(account.getUsername(), "a-secure-password");
    }

    private Account account(String username) {
        return accounts.saveAndFlush(new Account(username, passwordEncoder.encode("a-secure-password")));
    }

    private boolean attemptOwnershipTransfer(Account actor, Long workspaceId, Long newOwnerId) {
        return attemptApiOperation(() -> workspaces.transferOwnership(actor, workspaceId, newOwnerId));
    }

    private boolean attemptApiOperation(Runnable operation) {
        try {
            operation.run();
            return true;
        } catch (ApiException exception) {
            if (exception.getStatus() == HttpStatus.NOT_FOUND
                    || exception.getStatus() == HttpStatus.BAD_REQUEST) {
                return false;
            }
            throw exception;
        }
    }

    private Long createWorkspaceWithEditor(String name) {
        var workspace = workspaces.create(owner, new WorkspaceRequests.Create(name));
        var invitation = workspaces.invite(owner, workspace.id(),
                new WorkspaceRequests.Member(editor.getUsername(), WorkspaceRole.EDITOR));
        workspaces.acceptInvitation(editor, invitation.id());
        return workspace.id();
    }

    private boolean hasWorkspace(Account account, Long workspaceId) {
        return workspaces.list(account).stream().anyMatch(workspace -> workspace.id().equals(workspaceId));
    }

    private boolean ownsWorkspace(Account account, Long workspaceId) {
        return workspaces.list(account).stream()
                .filter(workspace -> workspace.id().equals(workspaceId))
                .findFirst().orElseThrow().owned();
    }

    private WorkspaceRole roleOf(Account memberAccount, Long workspaceId, Long accountId) {
        return workspaces.members(memberAccount, workspaceId).stream()
                .filter(member -> member.accountId().equals(accountId))
                .findFirst().orElseThrow().role();
    }

    private boolean[] runConcurrently(Supplier<Boolean> first, Supplier<Boolean> second) throws Exception {
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<Boolean> firstResult = executor.submit(() -> {
                ready.countDown();
                start.await();
                return first.get();
            });
            Future<Boolean> secondResult = executor.submit(() -> {
                ready.countDown();
                start.await();
                return second.get();
            });

            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            return new boolean[] {
                    firstResult.get(10, TimeUnit.SECONDS),
                    secondResult.get(10, TimeUnit.SECONDS)
            };
        } finally {
            start.countDown();
            executor.shutdownNow();
        }
    }

    private static SnippetRequest snippetRequest(List<String> tags) {
        return new SnippetRequest(
                "Integration snippet", "content", "plaintext", "PUBLIC", null,
                null, false, false, tags);
    }

    private static SnippetRequest workspaceSnippetRequest() {
        return new SnippetRequest(
                "Integration workspace snippet", "content", "plaintext", "PRIVATE", null,
                null, false, false, List.of());
    }
}
