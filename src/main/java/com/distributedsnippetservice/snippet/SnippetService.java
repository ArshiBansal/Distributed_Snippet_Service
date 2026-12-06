package com.distributedsnippetservice.snippet;

import com.distributedsnippetservice.account.Account;
import com.distributedsnippetservice.common.ApiException;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
public class SnippetService {
    private static final int MAX_CONTENT_BYTES = 100_000;
    private static final int MAX_QUERY_LENGTH = 100;
    private static final Set<Long> EXPIRATION_SECONDS = Set.of(3600L, 86_400L, 604_800L, 2_592_000L);
    private static final Pattern ID_PATTERN = Pattern.compile("^[a-f0-9]{32}$");

    private final SnippetRepository snippets;
    private final SnippetVersionRepository versions;
    private final PasswordEncoder passwordEncoder;

    public SnippetService(SnippetRepository snippets, SnippetVersionRepository versions,
                          PasswordEncoder passwordEncoder) {
        this.snippets = snippets;
        this.versions = versions;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    @CacheEvict(cacheNames = "public-snippets", allEntries = true)
    public SnippetView create(Account owner, SnippetRequest request) {
        validateRequest(request, false);
        Instant now = Instant.now();
        String id = UUID.randomUUID().toString().replace("-", "");
        String passwordHash = encodeOptionalPassword(request.password());
        Snippet snippet = new Snippet(
                id, owner, request.title().trim(), request.content(), request.language(),
                parseVisibility(request.visibility()), passwordHash, expirationFrom(request.expiresIn(), now), now);
        snippet = snippets.save(snippet);
        versions.save(new SnippetVersion(
                snippet, 1, snippet.getTitle(), snippet.getContent(), snippet.getLanguage(),
                snippet.getVisibility(), now));
        return SnippetView.from(snippet, true);
    }

    @Transactional(readOnly = true)
    @Cacheable(
            cacheNames = "public-snippets",
            key = "#p0 + ':' + #p1 + ':' + #p2",
            condition = "@snippetService.noUnexpiredExpiringPublicSnippets()")
    public SnippetPage searchPublic(String query, int page, int size) {
        validateSearch(query, page, size);
        Page<Snippet> result = snippets.searchPublic(
                escapeLikeWildcards(query.trim()), Instant.now(), pageRequest(page, size, "createdAt"));
        return toPage(result, page, size);
    }

    public boolean noUnexpiredExpiringPublicSnippets() {
        return !snippets.existsByVisibilityAndExpiresAtNotNullAndExpiresAtAfter(Visibility.PUBLIC, Instant.now());
    }

    @Transactional(readOnly = true)
    public SnippetPage searchOwned(Account owner, String query, int page, int size) {
        validateSearch(query, page, size);
        Page<Snippet> result = snippets.searchOwned(
                owner, escapeLikeWildcards(query.trim()), Instant.now(), pageRequest(page, size, "updatedAt"));
        return toPage(result, page, size);
    }

    @Transactional(readOnly = true)
    public SnippetView get(String id, Account viewer, String password) {
        Snippet snippet = findActive(id);
        boolean isOwner = isOwner(snippet, viewer);
        if (snippet.getVisibility() == Visibility.PRIVATE && !isOwner) {
            throw ApiException.notFound();
        }
        verifyPassword(snippet, password, isOwner);
        return SnippetView.from(snippet, isOwner);
    }

    @Transactional(readOnly = true)
    public String getRaw(String id, Account viewer, String password) {
        return get(id, viewer, password).content();
    }

    @Transactional
    @CacheEvict(cacheNames = "public-snippets", allEntries = true)
    public SnippetView update(String id, Account owner, SnippetRequest request) {
        validateRequest(request, true);
        Snippet snippet = snippets.findByIdAndOwner(id, owner).orElseThrow(ApiException::notFound);
        ensureActive(snippet);
        Instant now = Instant.now();
        String passwordHash = request.clearPassword()
                ? null
                : request.password() == null || request.password().isBlank()
                    ? snippet.getPasswordHash()
                    : passwordEncoder.encode(request.password());
        Instant expiresAt = request.keepExpiration()
                ? snippet.getExpiresAt()
                : expirationFrom(request.expiresIn(), now);
        snippet.update(
                request.title().trim(), request.content(), request.language(),
                parseVisibility(request.visibility()), passwordHash, expiresAt, now);
        snippets.save(snippet);
        versions.save(new SnippetVersion(
                snippet, snippet.getCurrentVersion(), snippet.getTitle(), snippet.getContent(),
                snippet.getLanguage(), snippet.getVisibility(), now));
        return SnippetView.from(snippet, true);
    }

    @Transactional
    @CacheEvict(cacheNames = "public-snippets", allEntries = true)
    public void delete(String id, Account owner) {
        Snippet snippet = snippets.findByIdAndOwner(id, owner).orElseThrow(ApiException::notFound);
        snippets.delete(snippet);
    }

    @Transactional(readOnly = true)
    public List<SnippetVersionView> history(String id, Account owner) {
        Snippet snippet = findActive(id);
        if (!isOwner(snippet, owner)) {
            throw ApiException.notFound();
        }
        return versions.findBySnippet_IdOrderByVersionNumberDesc(id).stream()
                .map(SnippetVersionView::from)
                .toList();
    }

    private Snippet findActive(String id) {
        if (id == null || !ID_PATTERN.matcher(id).matches()) {
            throw ApiException.notFound();
        }
        Snippet snippet = snippets.findById(id).orElseThrow(ApiException::notFound);
        ensureActive(snippet);
        return snippet;
    }

    private static void ensureActive(Snippet snippet) {
        if (snippet.getExpiresAt() != null && !snippet.getExpiresAt().isAfter(Instant.now())) {
            throw ApiException.notFound();
        }
    }

    private void verifyPassword(Snippet snippet, String password, boolean isOwner) {
        if (snippet.getPasswordHash() != null && !isOwner
                && (password == null
                    || password.getBytes(StandardCharsets.UTF_8).length > 72
                    || !passwordEncoder.matches(password, snippet.getPasswordHash()))) {
            throw ApiException.unauthorized("A valid snippet password is required.");
        }
    }

    private static boolean isOwner(Snippet snippet, Account viewer) {
        return viewer != null && snippet.getOwner().getId().equals(viewer.getId());
    }

    private void validateRequest(SnippetRequest request, boolean allowKeepExpiration) {
        if (request.content().getBytes(StandardCharsets.UTF_8).length > MAX_CONTENT_BYTES) {
            throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "Snippet content must be 100 KB or smaller.");
        }
        parseVisibility(request.visibility());
        if (request.expiresIn() != null && !EXPIRATION_SECONDS.contains(request.expiresIn())) {
            throw ApiException.badRequest("Choose a supported expiration or no expiration.");
        }
        if (!allowKeepExpiration && request.keepExpiration()) {
            throw ApiException.badRequest("New snippets cannot keep a previous expiration.");
        }
        if (request.keepExpiration() && request.expiresIn() != null) {
            throw ApiException.badRequest("Choose either a new expiration or keep the current expiration.");
        }
        if (request.password() != null && !request.password().isBlank()
                && (request.password().length() < 4
                    || request.password().getBytes(StandardCharsets.UTF_8).length > 72)) {
            throw ApiException.badRequest("Snippet password must be between 4 and 72 UTF-8 bytes.");
        }
        if (request.clearPassword() && (request.password() != null && !request.password().isBlank())) {
            throw ApiException.badRequest("Do not provide a replacement password while removing the current password.");
        }
        if (request.clearPassword() && !allowKeepExpiration) {
            throw ApiException.badRequest("A new snippet cannot clear an existing password.");
        }
    }

    private static Visibility parseVisibility(String visibility) {
        try {
            return Visibility.valueOf(visibility.trim().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw ApiException.badRequest("Visibility must be public, unlisted, or private.");
        }
    }

    private static Instant expirationFrom(Long expiresIn, Instant now) {
        return expiresIn == null ? null : now.plusSeconds(expiresIn);
    }

    private String encodeOptionalPassword(String password) {
        return password == null || password.isBlank() ? null : passwordEncoder.encode(password);
    }

    private static void validateSearch(String query, int page, int size) {
        if (query == null || query.length() > MAX_QUERY_LENGTH) {
            throw ApiException.badRequest("Search text must be 100 characters or fewer.");
        }
        if (page < 1 || size < 1 || size > 50) {
            throw ApiException.badRequest("Page must be positive and size must be between 1 and 50.");
        }
    }

    private static String escapeLikeWildcards(String query) {
        return query.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }

    private static PageRequest pageRequest(int page, int size, String sortBy) {
        return PageRequest.of(page - 1, size, Sort.by(Sort.Direction.DESC, sortBy));
    }

    private static SnippetPage toPage(Page<Snippet> result, int page, int size) {
        return new SnippetPage(
                result.getContent().stream().map(SnippetSummary::from).toList(),
                page, size, result.getTotalElements());
    }
}
