package com.distributedsnippetservice.snippet;

import com.distributedsnippetservice.account.Account;
import com.distributedsnippetservice.common.ApiException;
import com.distributedsnippetservice.workspace.Workspace;
import com.distributedsnippetservice.workspace.WorkspaceMemberRepository;
import com.distributedsnippetservice.workspace.WorkspaceService;
import jakarta.persistence.Version;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SnippetServiceTest {
    private SnippetRepository snippets;
    private SnippetVersionRepository versions;
    private SnippetFavoriteRepository favorites;
    private PasswordEncoder passwordEncoder;
    private WorkspaceService workspaces;
    private WorkspaceMemberRepository workspaceMembers;
    private SnippetService service;

    @BeforeEach
    void setUp() {
        snippets = mock(SnippetRepository.class);
        versions = mock(SnippetVersionRepository.class);
        favorites = mock(SnippetFavoriteRepository.class);
        passwordEncoder = mock(PasswordEncoder.class);
        workspaces = mock(WorkspaceService.class);
        workspaceMembers = mock(WorkspaceMemberRepository.class);
        service = new SnippetService(snippets, versions, favorites, passwordEncoder, workspaces, workspaceMembers);
    }

    @Test
    void createStoresAnInitialImmutableVersion() {
        Account owner = new Account("owner", "encoded");
        when(snippets.save(any(Snippet.class))).thenAnswer(invocation -> invocation.getArgument(0));
        SnippetRequest request = request("first", null, null, false);

        SnippetView saved = service.create(owner, request);

        assertEquals(1, saved.version());
        assertEquals("first", saved.content());
        verify(versions).save(any(SnippetVersion.class));
    }

    @Test
    void updateKeepsPasswordAndExpiryWhenRequestedAndAddsVersion() {
        Account owner = new Account("owner", "encoded");
        ReflectionTestUtils.setField(owner, "id", 1L);
        Snippet existing = new Snippet(
                "0123456789abcdef0123456789abcdef", owner, "title", "first",
                "plaintext", Visibility.PUBLIC, "$2a$hash", java.time.Instant.now().plusSeconds(3600),
                java.time.Instant.now());
        existing.replaceTags(java.util.Set.of("existing-tag"));
        when(snippets.findById(existing.getId())).thenReturn(Optional.of(existing));
        when(passwordEncoder.encode("replacement")).thenReturn("$2a$new-hash");

        SnippetView updated = service.update(
                existing.getId(), owner, request("second", "keep", null, false));

        assertEquals(2, updated.version());
        assertEquals(existing.getExpiresAt(), updated.expiresAt());
        assertEquals("$2a$hash", existing.getPasswordHash());
        assertEquals(java.util.Set.of("existing-tag"), existing.getTags());
        verify(versions).save(any(SnippetVersion.class));
    }

    @Test
    void updateRejectsExpiredSnippetsWithoutChangingThemAndHidesThemFromNonOwners() {
        Account owner = new Account("owner", "encoded");
        Account other = new Account("other", "encoded");
        ReflectionTestUtils.setField(owner, "id", 1L);
        ReflectionTestUtils.setField(other, "id", 2L);
        Snippet expired = new Snippet(
                "0123456789abcdef0123456789abcdef", owner, "title", "original",
                "plaintext", Visibility.PUBLIC, null, Instant.now().minusSeconds(1), Instant.now().minusSeconds(60));
        when(snippets.findById(expired.getId())).thenReturn(Optional.of(expired));

        ApiException ownerError = assertThrows(ApiException.class, () ->
                service.update(expired.getId(), owner, request("replacement", null, 3600L, false)));
        ApiException otherError = assertThrows(ApiException.class, () ->
                service.update(expired.getId(), other, request("replacement", null, 3600L, false)));

        assertEquals(HttpStatus.NOT_FOUND, ownerError.getStatus());
        assertEquals(HttpStatus.NOT_FOUND, otherError.getStatus());
        assertEquals("original", expired.getContent());
        assertEquals(1, expired.getCurrentVersion());
        verify(snippets, never()).save(any(Snippet.class));
        verify(versions, never()).save(any(SnippetVersion.class));
    }

    @Test
    void searchTrimsTheQueryForPublicAndOwnedFullTextSearch() {
        Account owner = new Account("owner", "encoded");
        ReflectionTestUtils.setField(owner, "id", 1L);
        when(snippets.searchPublic(anyString(), any(Instant.class), any(Pageable.class))).thenReturn(Page.empty());
        when(snippets.searchOwned(anyLong(), anyString(), any(Instant.class), any(Pageable.class)))
                .thenReturn(Page.empty());

        service.searchPublic("  50%_off!  ", 1, 10);
        service.searchOwned(owner, "  50%_off!  ", 1, 10);

        verify(snippets).searchPublic(eq("50%_off!"), any(Instant.class), any(Pageable.class));
        verify(snippets).searchOwned(eq(1L), eq("50%_off!"), any(Instant.class), any(Pageable.class));
    }

    @Test
    void favoriteSearchEscapesLikeWildcardsAndEscapeCharacters() {
        Account owner = new Account("owner", "encoded");
        ReflectionTestUtils.setField(owner, "id", 1L);
        when(favorites.findVisibleFavorites(anyLong(), any(Instant.class), anyString(), any(Pageable.class)))
                .thenReturn(Page.empty());

        service.listFavorites(owner, "  50%_off!  ", 1, 10);

        verify(favorites).findVisibleFavorites(
                eq(1L), any(Instant.class), eq("50!%!_off!!"), any(Pageable.class));
    }

    @Test
    void rejectsContentOverTheByteLimitBeforePersistence() {
        ApiException error = assertThrows(ApiException.class, () ->
                service.create(new Account("owner", "encoded"),
                        request("é".repeat(50_001), null, null, false)));

        assertEquals(HttpStatus.PAYLOAD_TOO_LARGE, error.getStatus());
    }

    @Test
    void acceptsSnippetPasswordAtMinimumUtf8ByteLength() {
        Account owner = new Account("owner", "encoded");
        when(snippets.save(any(Snippet.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(passwordEncoder.encode("éé")).thenReturn("encoded-password");
        SnippetRequest request = new SnippetRequest(
                "Test snippet", "content", "plaintext", "public", "éé",
                null, false, false, null);

        SnippetView created = service.create(owner, request);

        assertEquals("content", created.content());
        verify(passwordEncoder).encode("éé");
    }

    @Test
    void rejectsSnippetPasswordOverMaximumUtf8ByteLength() {
        SnippetRequest request = new SnippetRequest(
                "Test snippet", "content", "plaintext", "public", "é".repeat(37),
                null, false, false, null);

        ApiException error = assertThrows(ApiException.class, () ->
                service.create(new Account("owner", "encoded"), request));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatus());
        verify(snippets, never()).save(any(Snippet.class));
    }

    @Test
    void snippetUsesJpaOptimisticLockingForConcurrentUpdates() throws NoSuchFieldException {
        assertTrue(Snippet.class.getDeclaredField("lockVersion").isAnnotationPresent(Version.class));
    }

    @Test
    void normalizesTagsOnCreation() {
        when(snippets.save(any(Snippet.class))).thenAnswer(invocation -> invocation.getArgument(0));
        SnippetRequest tagged = new SnippetRequest(
                "Test snippet", "content", "plaintext", "public", null,
                null, false, false, java.util.List.of(" Java ", "backend", "JAVA"));

        SnippetView created = service.create(new Account("owner", "encoded"), tagged);

        assertEquals(java.util.List.of("backend", "java"), created.tags());
    }

    @Test
    void restoringAnOlderVersionCreatesANewCurrentVersion() {
        Account owner = new Account("owner", "encoded");
        ReflectionTestUtils.setField(owner, "id", 1L);
        String id = "0123456789abcdef0123456789abcdef";
        Snippet existing = new Snippet(
                id, owner, "title", "latest", "java", Visibility.PUBLIC, null, null, Instant.now());
        SnippetVersion oldVersion = new SnippetVersion(
                existing, 1, "older title", "older content", "kotlin", Visibility.UNLISTED, Instant.now());
        when(snippets.findById(id)).thenReturn(Optional.of(existing));
        when(versions.findBySnippet_IdAndVersionNumber(id, 1)).thenReturn(Optional.of(oldVersion));

        SnippetView restored = service.restoreVersion(id, owner, 1);

        assertEquals(2, restored.version());
        assertEquals("older content", restored.content());
        assertEquals("older title", restored.title());
        assertEquals(Visibility.PUBLIC, restored.visibility());
        verify(versions).save(any(SnippetVersion.class));
    }

    @Test
    void rotatingALinkReplacesTheIdAndMovesFavorites() {
        Account owner = new Account("owner", "encoded");
        String id = "0123456789abcdef0123456789abcdef";
        Snippet existing = new Snippet(
                id, owner, "title", "content", "java", Visibility.UNLISTED, null, null, Instant.now());
        when(snippets.findByIdAndOwner(id, owner)).thenReturn(Optional.of(existing));
        when(snippets.save(any(Snippet.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(versions.findBySnippet_IdOrderByVersionNumberDesc(id)).thenReturn(java.util.List.of());

        SnippetView rotated = service.rotateShareLink(id, owner);

        assertNotEquals(id, rotated.id());
        verify(favorites).moveFavorites(id, rotated.id());
        verify(snippets).delete(existing);
    }

    @Test
    void favoriteCanBeAddedForAnAccessibleSnippet() {
        Account owner = new Account("owner", "encoded");
        ReflectionTestUtils.setField(owner, "id", 1L);
        String id = "0123456789abcdef0123456789abcdef";
        Snippet snippet = new Snippet(
                id, owner, "title", "content", "java", Visibility.PUBLIC, null, null, Instant.now());
        when(snippets.findById(id)).thenReturn(Optional.of(snippet));

        FavoriteState result = service.setFavorite(id, owner, null, true);

        assertTrue(result.favorite());
        verify(favorites).save(any(SnippetFavorite.class));
    }

    @Test
    void protectedFavoriteCanBeRemovedWithoutTheSnippetPassword() {
        Account owner = new Account("owner", "encoded");
        ReflectionTestUtils.setField(owner, "id", 1L);
        String id = "0123456789abcdef0123456789abcdef";
        Snippet snippet = new Snippet(
                id, owner, "title", "content", "java", Visibility.PUBLIC, "$2a$hash", null, Instant.now());
        SnippetFavorite existing = new SnippetFavorite(owner, snippet);
        when(snippets.findById(id)).thenReturn(Optional.of(snippet));
        when(favorites.findByAccount_IdAndSnippet_Id(1L, id)).thenReturn(Optional.of(existing));

        FavoriteState result = service.setFavorite(id, owner, null, false);

        assertFalse(result.favorite());
        verify(favorites).delete(existing);
        verify(passwordEncoder, never()).matches(anyString(), anyString());
    }

    @Test
    void rejectsPublicVisibilityWhenCreatingAWorkspaceSnippet() {
        Account owner = new Account("owner", "encoded");
        ReflectionTestUtils.setField(owner, "id", 1L);
        Workspace workspace = new Workspace("Team", owner);
        ReflectionTestUtils.setField(workspace, "id", 7L);
        when(workspaces.requireEditor(owner, 7L)).thenReturn(workspace);

        ApiException error = assertThrows(ApiException.class,
                () -> service.createInWorkspace(owner, 7L,
                        new SnippetRequest("Test", "content", "plaintext", "PUBLIC",
                                null, null, false, false, null)));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatus());
        verify(snippets, never()).save(any(Snippet.class));
    }

    @Test
    void rejectsPublicVisibilityWhenUpdatingAWorkspaceSnippet() {
        Account editor = new Account("editor", "encoded");
        ReflectionTestUtils.setField(editor, "id", 2L);
        Account owner = new Account("owner", "encoded");
        ReflectionTestUtils.setField(owner, "id", 1L);
        Workspace workspace = new Workspace("Team", owner);
        ReflectionTestUtils.setField(workspace, "id", 7L);
        String id = "0123456789abcdef0123456789abcdef";
        Snippet snippet = new Snippet(
                id, owner, workspace, "title", "content", "plaintext",
                Visibility.PRIVATE, null, null, Instant.now());
        when(snippets.findById(id)).thenReturn(Optional.of(snippet));
        when(workspaceMembers.findRole(workspace.getId(), 2L))
                .thenReturn(Optional.of(com.distributedsnippetservice.workspace.WorkspaceRole.EDITOR));

        ApiException error = assertThrows(ApiException.class,
                () -> service.update(id, editor,
                        new SnippetRequest("Test", "new content", "plaintext", "PUBLIC",
                                null, null, true, false, null)));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatus());
        assertEquals("content", snippet.getContent());
        verify(snippets, never()).save(any(Snippet.class));
    }

    @Test
    void rejectsUnsupportedExpiryValues() {
        ApiException error = assertThrows(ApiException.class, () ->
                service.create(new Account("owner", "encoded"),
                        request("small", null, 123L, false)));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatus());
    }

    @Test
    void rejectsInvalidTagsBeforePersistence() {
        SnippetRequest tagged = new SnippetRequest(
                "Test snippet", "content", "plaintext", "public", null,
                null, false, false, java.util.List.of("valid", "bad!"));

        ApiException error = assertThrows(ApiException.class, () ->
                service.create(new Account("owner", "encoded"), tagged));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatus());
        verify(snippets, never()).save(any(Snippet.class));
    }

    @Test
    void privateSnippetsAreNotConfirmedToOtherAccounts() {
        Account owner = new Account("owner", "encoded");
        Account other = new Account("other", "encoded");
        ReflectionTestUtils.setField(owner, "id", 1L);
        ReflectionTestUtils.setField(other, "id", 2L);
        Snippet privateSnippet = new Snippet(
                "0123456789abcdef0123456789abcdef", owner, "hidden", "private text",
                "plaintext", Visibility.PRIVATE, null, null, java.time.Instant.now());
        when(snippets.findById(privateSnippet.getId())).thenReturn(Optional.of(privateSnippet));

        ApiException error = assertThrows(ApiException.class, () -> service.get(privateSnippet.getId(), other, null));
        assertEquals(HttpStatus.NOT_FOUND, error.getStatus());
        assertTrue(service.get(privateSnippet.getId(), owner, null).isOwner());
    }

    @Test
    void protectedPublicSnippetsRequireTheSuppliedPassword() {
        Account owner = new Account("owner", "encoded");
        Account viewer = new Account("viewer", "encoded");
        ReflectionTestUtils.setField(owner, "id", 1L);
        ReflectionTestUtils.setField(viewer, "id", 2L);
        Snippet protectedSnippet = new Snippet(
                "0123456789abcdef0123456789abcdef", owner, "shared", "read only",
                "plaintext", Visibility.PUBLIC, "$2a$hash", null, java.time.Instant.now());
        when(snippets.findById(protectedSnippet.getId())).thenReturn(Optional.of(protectedSnippet));
        when(passwordEncoder.matches("wrong", "$2a$hash")).thenReturn(false);
        when(passwordEncoder.matches("correct", "$2a$hash")).thenReturn(true);

        ApiException error = assertThrows(ApiException.class,
                () -> service.get(protectedSnippet.getId(), viewer, "wrong"));
        assertEquals(HttpStatus.UNAUTHORIZED, error.getStatus());
        assertEquals("read only", service.get(protectedSnippet.getId(), viewer, "correct").content());
    }

    private static SnippetRequest request(String content, String expiryMode, Long expiresIn, boolean clearPassword) {
        return new SnippetRequest(
                "Test snippet", content, "plaintext", "public", null,
                expiresIn, "keep".equals(expiryMode), clearPassword, null);
    }
}
