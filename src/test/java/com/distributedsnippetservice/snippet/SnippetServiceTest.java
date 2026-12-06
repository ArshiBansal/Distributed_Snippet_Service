package com.distributedsnippetservice.snippet;

import com.distributedsnippetservice.account.Account;
import com.distributedsnippetservice.common.ApiException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SnippetServiceTest {
    private SnippetRepository snippets;
    private SnippetVersionRepository versions;
    private PasswordEncoder passwordEncoder;
    private SnippetService service;

    @BeforeEach
    void setUp() {
        snippets = mock(SnippetRepository.class);
        versions = mock(SnippetVersionRepository.class);
        passwordEncoder = mock(PasswordEncoder.class);
        service = new SnippetService(snippets, versions, passwordEncoder);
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
        Snippet existing = new Snippet(
                "0123456789abcdef0123456789abcdef", owner, "title", "first",
                "plaintext", Visibility.PUBLIC, "$2a$hash", java.time.Instant.now().plusSeconds(3600),
                java.time.Instant.now());
        when(snippets.findByIdAndOwner(existing.getId(), owner)).thenReturn(Optional.of(existing));
        when(passwordEncoder.encode("replacement")).thenReturn("$2a$new-hash");

        SnippetView updated = service.update(
                existing.getId(), owner, request("second", "keep", null, false));

        assertEquals(2, updated.version());
        assertEquals(existing.getExpiresAt(), updated.expiresAt());
        assertEquals("$2a$hash", existing.getPasswordHash());
        verify(versions).save(any(SnippetVersion.class));
    }

    @Test
    void rejectsContentOverTheByteLimitBeforePersistence() {
        ApiException error = assertThrows(ApiException.class, () ->
                service.create(new Account("owner", "encoded"),
                        request("é".repeat(50_001), null, null, false)));

        assertEquals(HttpStatus.PAYLOAD_TOO_LARGE, error.getStatus());
    }

    @Test
    void rejectsUnsupportedExpiryValues() {
        ApiException error = assertThrows(ApiException.class, () ->
                service.create(new Account("owner", "encoded"),
                        request("small", null, 123L, false)));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatus());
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
                expiresIn, "keep".equals(expiryMode), clearPassword);
    }
}
