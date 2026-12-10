package com.distributedsnippetservice.account;

import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody AuthRequests.Credentials credentials) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(authService.register(credentials));
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody AuthRequests.Credentials credentials) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(authService.login(credentials));
    }

    @PostMapping("/logout")
    public ResponseEntity<Map<String, Boolean>> logout(
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        authService.logout(authorization);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Map.of("ok", true));
    }

    @GetMapping("/me")
    public ResponseEntity<AccountView> me(@AuthenticationPrincipal Account account) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(AccountView.from(account));
    }

    @PutMapping("/password")
    public ResponseEntity<Map<String, Boolean>> changePassword(
            @AuthenticationPrincipal Account account,
            @Valid @RequestBody AuthRequests.PasswordChange change) {
        authService.changePassword(account, change);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Map.of("ok", true));
    }

    @DeleteMapping("/me")
    public ResponseEntity<Void> deleteAccount(
            @AuthenticationPrincipal Account account,
            @Valid @RequestBody AuthRequests.PasswordConfirmation confirmation) {
        authService.deleteAccount(account, confirmation.password());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/sessions/revoke")
    public ResponseEntity<Map<String, Boolean>> revokeAllSessions(@AuthenticationPrincipal Account account) {
        authService.revokeAllSessions(account);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Map.of("ok", true));
    }
}
