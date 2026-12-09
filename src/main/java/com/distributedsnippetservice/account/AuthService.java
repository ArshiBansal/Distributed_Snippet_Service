package com.distributedsnippetservice.account;

import com.distributedsnippetservice.common.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.Base64;
import java.util.Locale;

@Service
public class AuthService {
    private static final String SESSION_PREFIX = "snippet:session:";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final AccountRepository accounts;
    private final PasswordEncoder passwordEncoder;
    private final StringRedisTemplate redis;
    private final Duration sessionTtl;

    public AuthService(AccountRepository accounts, PasswordEncoder passwordEncoder,
                       StringRedisTemplate redis, @Value("${app.session.ttl}") Duration sessionTtl) {
        this.accounts = accounts;
        this.passwordEncoder = passwordEncoder;
        this.redis = redis;
        this.sessionTtl = sessionTtl;
    }

    @Transactional
    public AuthResponse register(AuthRequests.Credentials credentials) {
        validateBcryptPassword(credentials.password());
        String username = credentials.username().trim().toLowerCase(Locale.ROOT);
        if (accounts.existsByUsernameIgnoreCase(username)) {
            throw new ApiException(HttpStatus.CONFLICT, "That username is already registered.");
        }
        Account account = accounts.save(new Account(username, passwordEncoder.encode(credentials.password())));
        return createSession(account);
    }

    @Transactional(readOnly = true)
    public AuthResponse login(AuthRequests.Credentials credentials) {
        validateBcryptPassword(credentials.password());
        Account account = accounts.findByUsernameIgnoreCase(credentials.username().trim())
                .orElseThrow(() -> ApiException.unauthorized("Username or password is incorrect."));
        if (!passwordEncoder.matches(credentials.password(), account.getPasswordHash())) {
            throw ApiException.unauthorized("Username or password is incorrect.");
        }
        return createSession(account);
    }

    public Account getSessionAccount(String token) {
        if (token == null || token.isBlank()) {
            return null;
        }
        String key = sessionKey(token);
        String accountId = redis.opsForValue().get(key);
        if (accountId == null) {
            return null;
        }
        try {
            return accounts.findById(Long.parseLong(accountId)).orElse(null);
        } catch (NumberFormatException ignored) {
            redis.delete(key);
            return null;
        }
    }

    public void logout(String authorizationHeader) {
        String token = bearerToken(authorizationHeader);
        if (token != null) {
            redis.delete(sessionKey(token));
        }
    }

    public static String bearerToken(String authorizationHeader) {
        if (authorizationHeader == null || !authorizationHeader.startsWith("Bearer ")) {
            return null;
        }
        return authorizationHeader.substring(7).trim();
    }

    private AuthResponse createSession(Account account) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        redis.opsForValue().set(sessionKey(token), account.getId().toString(), sessionTtl);
        return new AuthResponse(token, AccountView.from(account));
    }

    private static String sessionKey(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return SESSION_PREFIX + java.util.HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is required by the Java runtime.", exception);
        }
    }

    private static void validateBcryptPassword(String password) {
        int passwordBytes = password.getBytes(StandardCharsets.UTF_8).length;
        if (passwordBytes < 10 || passwordBytes > 72) {
            throw ApiException.badRequest("Password must be between 10 and 72 UTF-8 bytes.");
        }
    }
}
