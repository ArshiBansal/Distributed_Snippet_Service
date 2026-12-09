package com.distributedsnippetservice.snippet;

import com.distributedsnippetservice.account.Account;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.List;

@RestController
@RequestMapping("/api")
public class SnippetController {
    private final SnippetService snippetService;

    public SnippetController(SnippetService snippetService) {
        this.snippetService = snippetService;
    }

    @GetMapping("/health")
    public java.util.Map<String, String> health() {
        return java.util.Map.of("status", "ok");
    }

    @GetMapping("/snippets")
    public ResponseEntity<SnippetPage> searchPublic(
            @RequestParam(name = "q", defaultValue = "") String q,
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "size", defaultValue = "20") int size) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(snippetService.searchPublic(q, page, size));
    }

    @GetMapping("/snippets/mine")
    public ResponseEntity<SnippetPage> searchOwned(
            @AuthenticationPrincipal Account owner,
            @RequestParam(name = "q", defaultValue = "") String q,
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "size", defaultValue = "20") int size) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(snippetService.searchOwned(owner, q, page, size));
    }

    @PostMapping("/snippets")
    public ResponseEntity<SnippetView> create(
            @AuthenticationPrincipal Account owner,
            @Valid @RequestBody SnippetRequest request,
            UriComponentsBuilder uriBuilder) {
        SnippetView snippet = snippetService.create(owner, request);
        return ResponseEntity.created(uriBuilder.path("/api/snippets/{id}").build(snippet.id()))
                .cacheControl(CacheControl.noStore()).body(snippet);
    }

    @GetMapping("/snippets/{id}")
    public ResponseEntity<SnippetView> get(
            @PathVariable("id") String id,
            @AuthenticationPrincipal Account viewer,
            @RequestHeader(value = "X-Snippet-Password", required = false) String password) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(snippetService.get(id, viewer, password));
    }

    @GetMapping(value = "/snippets/{id}/raw", produces = MediaType.TEXT_PLAIN_VALUE)
    public ResponseEntity<String> raw(
            @PathVariable("id") String id,
            @AuthenticationPrincipal Account viewer,
            @RequestHeader(value = "X-Snippet-Password", required = false) String password) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline")
                .body(snippetService.getRaw(id, viewer, password));
    }

    @PutMapping("/snippets/{id}")
    public ResponseEntity<SnippetView> update(
            @PathVariable("id") String id,
            @AuthenticationPrincipal Account owner,
            @Valid @RequestBody SnippetRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(snippetService.update(id, owner, request));
    }

    @PostMapping("/snippets/{id}/versions/{version}/restore")
    public ResponseEntity<SnippetView> restoreVersion(
            @PathVariable("id") String id,
            @PathVariable("version") int version,
            @AuthenticationPrincipal Account owner) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(snippetService.restoreVersion(id, owner, version));
    }

    @PostMapping("/snippets/{id}/rotate-link")
    public ResponseEntity<SnippetView> rotateShareLink(
            @PathVariable("id") String id,
            @AuthenticationPrincipal Account owner) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(snippetService.rotateShareLink(id, owner));
    }

    @GetMapping("/snippets/favorites")
    public ResponseEntity<SnippetPage> listFavorites(
            @AuthenticationPrincipal Account owner,
            @RequestParam(name = "q", defaultValue = "") String q,
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "size", defaultValue = "20") int size) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(snippetService.listFavorites(owner, q, page, size));
    }

    @PostMapping("/snippets/{id}/favorite")
    public FavoriteState addFavorite(
            @PathVariable("id") String id,
            @AuthenticationPrincipal Account owner,
            @RequestHeader(value = "X-Snippet-Password", required = false) String password) {
        return snippetService.setFavorite(id, owner, password, true);
    }

    @DeleteMapping("/snippets/{id}/favorite")
    public FavoriteState removeFavorite(
            @PathVariable("id") String id,
            @AuthenticationPrincipal Account owner) {
        return snippetService.setFavorite(id, owner, null, false);
    }

    @DeleteMapping("/snippets/{id}")
    public ResponseEntity<Void> delete(@PathVariable("id") String id, @AuthenticationPrincipal Account owner) {
        snippetService.delete(id, owner);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/snippets/{id}/versions")
    public ResponseEntity<List<SnippetVersionView>> history(
            @PathVariable("id") String id,
            @AuthenticationPrincipal Account owner) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(snippetService.history(id, owner));
    }
}
