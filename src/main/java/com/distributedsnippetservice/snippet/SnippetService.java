package com.distributedsnippetservice.snippet;

import com.distributedsnippetservice.account.Account;
import com.distributedsnippetservice.common.ApiException;
import com.distributedsnippetservice.workspace.Workspace;
import com.distributedsnippetservice.workspace.WorkspaceMemberRepository;
import com.distributedsnippetservice.workspace.WorkspaceRole;
import com.distributedsnippetservice.workspace.WorkspaceService;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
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
    private final SnippetFavoriteRepository favorites;
    private final PasswordEncoder passwordEncoder;
    private final WorkspaceService workspaces;
    private final WorkspaceMemberRepository workspaceMembers;

    public SnippetService(SnippetRepository snippets, SnippetVersionRepository versions,
                          SnippetFavoriteRepository favorites,
                          PasswordEncoder passwordEncoder, WorkspaceService workspaces,
                          WorkspaceMemberRepository workspaceMembers) {
        this.snippets = snippets;
        this.versions = versions;
        this.favorites = favorites;
        this.passwordEncoder = passwordEncoder;
        this.workspaces = workspaces;
        this.workspaceMembers = workspaceMembers;
    }

    @Transactional
    @CacheEvict(cacheNames = "public-snippets", allEntries = true)
    public SnippetView create(Account owner, SnippetRequest request) {
        return createInternal(owner, null, request);
    }

    @Transactional
    @CacheEvict(cacheNames = "public-snippets", allEntries = true)
    public SnippetView createInWorkspace(Account owner, Long workspaceId, SnippetRequest request) {
        Workspace workspace = workspaces.requireEditor(owner, workspaceId);
        return createInternal(owner, workspace, request);
    }

    private SnippetView createInternal(Account owner, Workspace workspace, SnippetRequest request) {
        Set<String> tags = validateRequest(request, false);
        Visibility visibility = parseVisibility(request.visibility());
        if (workspace != null && visibility != Visibility.PRIVATE) {
            throw ApiException.badRequest("Workspace snippets must be private.");
        }
        Instant now = Instant.now();
        String id = UUID.randomUUID().toString().replace("-", "");
        String passwordHash = encodeOptionalPassword(request.password());
        Snippet snippet = new Snippet(
                id, owner, workspace, request.title().trim(), request.content(), request.language(),
                workspace == null ? visibility : Visibility.PRIVATE,
                passwordHash, expirationFrom(request.expiresIn(), now), now);
        snippet.replaceTags(tags);
        snippet = snippets.save(snippet);
        versions.save(new SnippetVersion(
                snippet, 1, snippet.getTitle(), snippet.getContent(), snippet.getLanguage(),
                snippet.getVisibility(), now));
        if (workspace != null) {
            workspaces.recordSnippetActivity(owner, workspace, "created", snippet.getTitle());
        }
        return SnippetView.from(snippet, true, false);
    }

    @Transactional(readOnly = true)
    @Cacheable(
            cacheNames = "public-snippets",
            key = "#p0 + ':' + #p1 + ':' + #p2",
            condition = "@snippetService.noUnexpiredExpiringPublicSnippets()")
    public SnippetPage searchPublic(String query, int page, int size) {
        validateSearch(query, page, size);
        Page<Snippet> result = snippets.searchPublic(
                query.trim(), Instant.now(), pageRequest(page, size));
        return toPage(result, page, size);
    }

    @Transactional(readOnly = true)
    public SnippetPage searchWorkspace(Account viewer, Long workspaceId, String query, int page, int size) {
        validateSearch(query, page, size);
        workspaces.requireMember(viewer, workspaceId);
        return toPage(snippets.searchWorkspace(
                workspaceId, query.trim(), Instant.now(), pageRequest(page, size)), page, size);
    }

    public boolean noUnexpiredExpiringPublicSnippets() {
        return !snippets.existsByVisibilityAndExpiresAtNotNullAndExpiresAtAfter(Visibility.PUBLIC, Instant.now());
    }

    @Transactional(readOnly = true)
    public SnippetPage searchOwned(Account owner, String query, int page, int size) {
        validateSearch(query, page, size);
        Page<Snippet> result = snippets.searchOwned(
                owner.getId(), query.trim(), Instant.now(), pageRequest(page, size));
        return toPage(result, page, size);
    }

    @Transactional(readOnly = true)
    public SnippetView get(String id, Account viewer, String password) {
        Snippet snippet = findActive(id);
        boolean isOwner = canEdit(snippet, viewer);
        if (snippet.getWorkspace() != null) {
            requireWorkspaceMember(snippet, viewer);
        } else if (snippet.getVisibility() == Visibility.PRIVATE && !isOwner) {
            throw ApiException.notFound();
        }
        verifyPassword(snippet, password, isOwner);
        boolean isFavorite = viewer != null
                && favorites.findByAccount_IdAndSnippet_Id(viewer.getId(), snippet.getId()).isPresent();
        return SnippetView.from(snippet, isOwner, isFavorite);
    }

    @Transactional(readOnly = true)
    public String getRaw(String id, Account viewer, String password) {
        return get(id, viewer, password).content();
    }

    @Transactional
    @CacheEvict(cacheNames = "public-snippets", allEntries = true)
    public SnippetView update(String id, Account owner, SnippetRequest request) {
        Set<String> tags = validateRequest(request, true);
        Snippet snippet = snippets.findById(id).orElseThrow(ApiException::notFound);
        requireCanEdit(snippet, owner);
        ensureActive(snippet);
        Instant now = Instant.now();
        Visibility visibility;
        if (snippet.getWorkspace() == null) {
            visibility = parseVisibility(request.visibility());
        } else {
            Visibility requestedVisibility = parseVisibility(request.visibility());
            if (requestedVisibility != Visibility.PRIVATE) {
                throw ApiException.badRequest("Workspace snippets must be private.");
            }
            visibility = Visibility.PRIVATE;
        }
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
                visibility,
                passwordHash, expiresAt, now);
        if (request.tags() != null) {
            snippet.replaceTags(tags);
        }
        snippets.save(snippet);
        versions.save(new SnippetVersion(
                snippet, snippet.getCurrentVersion(), snippet.getTitle(), snippet.getContent(),
                snippet.getLanguage(), snippet.getVisibility(), now));
        if (snippet.getWorkspace() != null) {
            workspaces.recordSnippetActivity(owner, snippet.getWorkspace(), "updated", snippet.getTitle());
        }
        boolean isFavorite = favorites.findByAccount_IdAndSnippet_Id(owner.getId(), id).isPresent();
        return SnippetView.from(snippet, true, isFavorite);
    }

    @Transactional
    @CacheEvict(cacheNames = "public-snippets", allEntries = true)
    public SnippetView restoreVersion(String id, Account owner, int versionNumber) {
        Snippet current = snippets.findById(id).orElseThrow(ApiException::notFound);
        requireCanEdit(current, owner);
        ensureActive(current);
        SnippetVersion version = versions.findBySnippet_IdAndVersionNumber(id, versionNumber)
                .orElseThrow(ApiException::notFound);
        SnippetRequest request = new SnippetRequest(
                version.getTitle(), version.getContent(), version.getLanguage(), current.getVisibility().name(),
                null, null, true, false, current.getTags().stream().toList());
        return update(id, owner, request);
    }

    @Transactional
    @CacheEvict(cacheNames = "public-snippets", allEntries = true)
    public SnippetView rotateShareLink(String id, Account owner) {
        Snippet current = snippets.findByIdAndOwner(id, owner).orElseThrow(ApiException::notFound);
        ensureActive(current);
        if (current.getVisibility() == Visibility.PRIVATE) {
            throw ApiException.badRequest("Private snippets do not have a share link to rotate.");
        }
        String newId = UUID.randomUUID().toString().replace("-", "");
        List<SnippetVersion> previousVersions = versions.findBySnippet_IdOrderByVersionNumberDesc(id);
        Snippet replacement = snippets.save(current.copyWithId(newId));
        snippets.flush();
        versions.saveAll(previousVersions.stream()
                .map(version -> new SnippetVersion(
                        replacement, version.getVersionNumber(), version.getTitle(), version.getContent(),
                        version.getLanguage(), version.getVisibility(), version.getCreatedAt()))
                .toList());
        versions.flush();
        favorites.moveFavorites(id, newId);
        snippets.delete(current);
        boolean isFavorite = favorites.findByAccount_IdAndSnippet_Id(owner.getId(), newId).isPresent();
        return SnippetView.from(replacement, true, isFavorite);
    }

    @Transactional(readOnly = true)
    public SnippetPage listFavorites(Account owner, String query, int page, int size) {
        validateSearch(query, page, size);
        var result = favorites.findVisibleFavorites(
                owner.getId(), Instant.now(), escapeLikeWildcards(query.trim()), pageRequest(page, size));
        return toPage(result, page, size);
    }

    private static String escapeLikeWildcards(String query) {
        return query.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }

    @Transactional
    public FavoriteState setFavorite(String id, Account owner, String password, boolean favorite) {
        Snippet snippet = findActive(id);
        boolean isOwner = canEdit(snippet, owner);
        if (snippet.getWorkspace() != null) {
            requireWorkspaceMember(snippet, owner);
        } else if (snippet.getVisibility() == Visibility.PRIVATE && !isOwner) {
            throw ApiException.notFound();
        }
        if (favorite) {
            verifyPassword(snippet, password, isOwner);
        }
        var existing = favorites.findByAccount_IdAndSnippet_Id(owner.getId(), id);
        if (favorite && existing.isEmpty()) {
            favorites.save(new SnippetFavorite(owner, snippet));
        } else if (!favorite && existing.isPresent()) {
            favorites.delete(existing.get());
        }
        return new FavoriteState(favorite);
    }

    @Transactional
    @CacheEvict(cacheNames = "public-snippets", allEntries = true)
    public void delete(String id, Account owner) {
        Snippet snippet = snippets.findById(id).orElseThrow(ApiException::notFound);
        requireCanEdit(snippet, owner);
        if (snippet.getWorkspace() != null) {
            workspaces.recordSnippetActivity(owner, snippet.getWorkspace(), "deleted", snippet.getTitle());
        }
        snippets.delete(snippet);
    }

    @Transactional(readOnly = true)
    public List<SnippetVersionView> history(String id, Account owner) {
        Snippet snippet = findActive(id);
        requireCanEdit(snippet, owner);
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

    private boolean canEdit(Snippet snippet, Account viewer) {
        if (viewer == null || viewer.getId() == null) {
            return false;
        }
        if (snippet.getWorkspace() != null) {
            return workspaceMembers.findRole(snippet.getWorkspace().getId(), viewer.getId())
                    .map(role -> role != WorkspaceRole.VIEWER)
                    .orElse(false);
        }
        return viewer != null && snippet.getOwner().getId().equals(viewer.getId());
    }

    private void requireWorkspaceMember(Snippet snippet, Account viewer) {
        if (viewer == null || workspaceMembers.findByWorkspace_IdAndAccount_Id(
                snippet.getWorkspace().getId(), viewer.getId()).isEmpty()) {
            throw ApiException.notFound();
        }
    }

    private void requireCanEdit(Snippet snippet, Account actor) {
        if (snippet.getWorkspace() == null) {
            if (!canEdit(snippet, actor)) {
                throw ApiException.notFound();
            }
            return;
        }
        WorkspaceRole role = workspaceMembers.findRole(snippet.getWorkspace().getId(), actor.getId())
                .orElseThrow(ApiException::notFound);
        if (role == WorkspaceRole.VIEWER) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Editor access is required for this workspace.");
        }
    }

    private Set<String> validateRequest(SnippetRequest request, boolean allowKeepExpiration) {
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
        if (request.password() != null && !request.password().isBlank()) {
            int passwordBytes = request.password().getBytes(StandardCharsets.UTF_8).length;
            if (passwordBytes < 4 || passwordBytes > 72) {
                throw ApiException.badRequest("Snippet password must be between 4 and 72 UTF-8 bytes.");
            }
        }
        if (request.clearPassword() && (request.password() != null && !request.password().isBlank())) {
            throw ApiException.badRequest("Do not provide a replacement password while removing the current password.");
        }
        if (request.clearPassword() && !allowKeepExpiration) {
            throw ApiException.badRequest("A new snippet cannot clear an existing password.");
        }
        return normalizeTags(request.tags());
    }

    private static Set<String> normalizeTags(List<String> values) {
        if (values == null || values.isEmpty()) {
            return Set.of();
        }
        Set<String> tags = new LinkedHashSet<>();
        for (String value : values) {
            if (value == null) {
                throw ApiException.badRequest("Tags must be non-empty words of up to 24 characters.");
            }
            String tag = value.trim().toLowerCase(Locale.ROOT);
            if (!tag.matches("^[a-z0-9][a-z0-9 _-]{0,23}$")) {
                throw ApiException.badRequest("Tags must start with a letter or number and use only letters, numbers, spaces, _ or -.");
            }
            tags.add(tag);
            if (tags.size() > 12) {
                throw ApiException.badRequest("A snippet can have at most 12 tags.");
            }
        }
        return tags;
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

    private static PageRequest pageRequest(int page, int size) {
        return PageRequest.of(page - 1, size);
    }

    private static SnippetPage toPage(Page<Snippet> result, int page, int size) {
        return new SnippetPage(
                result.getContent().stream().map(SnippetSummary::from).toList(),
                page, size, result.getTotalElements());
    }
}
