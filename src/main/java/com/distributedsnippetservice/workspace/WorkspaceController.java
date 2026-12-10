package com.distributedsnippetservice.workspace;

import com.distributedsnippetservice.account.Account;
import com.distributedsnippetservice.snippet.SnippetPage;
import com.distributedsnippetservice.snippet.SnippetRequest;
import com.distributedsnippetservice.snippet.SnippetService;
import com.distributedsnippetservice.snippet.SnippetView;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/workspaces")
public class WorkspaceController {
    private final WorkspaceService workspaces;
    private final SnippetService snippets;

    public WorkspaceController(WorkspaceService workspaces, SnippetService snippets) {
        this.workspaces = workspaces;
        this.snippets = snippets;
    }

    @GetMapping
    public ResponseEntity<List<WorkspaceView>> list(@AuthenticationPrincipal Account account) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(workspaces.list(account));
    }

    @PostMapping
    public ResponseEntity<WorkspaceView> create(
            @AuthenticationPrincipal Account account, @Valid @RequestBody WorkspaceRequests.Create request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(workspaces.create(account, request));
    }

    @GetMapping("/{workspaceId}/members")
    public ResponseEntity<List<WorkspaceMemberView>> members(
            @AuthenticationPrincipal Account account, @PathVariable("workspaceId") Long workspaceId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(workspaces.members(account, workspaceId));
    }

    @PostMapping("/{workspaceId}/members")
    public ResponseEntity<WorkspaceMemberView> invite(
            @AuthenticationPrincipal Account account,
            @PathVariable("workspaceId") Long workspaceId,
            @Valid @RequestBody WorkspaceRequests.Member request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(workspaces.invite(account, workspaceId, request));
    }

    @PutMapping("/{workspaceId}/members/{accountId}")
    public ResponseEntity<WorkspaceMemberView> updateMember(
            @AuthenticationPrincipal Account account,
            @PathVariable("workspaceId") Long workspaceId,
            @PathVariable("accountId") Long accountId,
            @Valid @RequestBody WorkspaceRequests.Member request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(workspaces.updateMember(account, workspaceId, accountId, request));
    }

    @DeleteMapping("/{workspaceId}/members/{accountId}")
    public ResponseEntity<Void> removeMember(
            @AuthenticationPrincipal Account account,
            @PathVariable("workspaceId") Long workspaceId,
            @PathVariable("accountId") Long accountId) {
        workspaces.removeMember(account, workspaceId, accountId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{workspaceId}/transfer")
    public ResponseEntity<Map<String, Boolean>> transferOwnership(
            @AuthenticationPrincipal Account account,
            @PathVariable("workspaceId") Long workspaceId,
            @Valid @RequestBody WorkspaceRequests.Transfer request) {
        workspaces.transferOwnership(account, workspaceId, request.accountId());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Map.of("ok", true));
    }

    @DeleteMapping("/{workspaceId}")
    public ResponseEntity<Void> delete(
            @AuthenticationPrincipal Account account, @PathVariable("workspaceId") Long workspaceId) {
        workspaces.delete(account, workspaceId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{workspaceId}/snippets")
    public ResponseEntity<SnippetPage> snippets(
            @AuthenticationPrincipal Account account,
            @PathVariable("workspaceId") Long workspaceId,
            @RequestParam(name = "q", defaultValue = "") String query,
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "size", defaultValue = "20") int size) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(snippets.searchWorkspace(account, workspaceId, query, page, size));
    }

    @PostMapping("/{workspaceId}/snippets")
    public ResponseEntity<SnippetView> createSnippet(
            @AuthenticationPrincipal Account account,
            @PathVariable("workspaceId") Long workspaceId,
            @Valid @RequestBody SnippetRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(snippets.createInWorkspace(account, workspaceId, request));
    }
}
