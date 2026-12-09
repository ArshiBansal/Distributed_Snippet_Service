package com.distributedsnippetservice.account;

import com.distributedsnippetservice.common.ApiException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuthServiceTest {
    private AccountRepository accounts;
    private PasswordEncoder passwordEncoder;
    private StringRedisTemplate redis;
    private AuthService service;

    @BeforeEach
    void setUp() {
        accounts = mock(AccountRepository.class);
        passwordEncoder = mock(PasswordEncoder.class);
        redis = mock(StringRedisTemplate.class);
        service = new AuthService(accounts, passwordEncoder, redis, Duration.ofHours(1));
    }

    @Test
    void rejectsPasswordsOutsideTheUtf8ByteRange() {
        ApiException tooShort = assertThrows(ApiException.class, () ->
                service.register(new AuthRequests.Credentials("alice", "123456789")));
        ApiException tooLong = assertThrows(ApiException.class, () ->
                service.register(new AuthRequests.Credentials("alice", "a".repeat(73))));

        assertEquals(HttpStatus.BAD_REQUEST, tooShort.getStatus());
        assertEquals(HttpStatus.BAD_REQUEST, tooLong.getStatus());
        verify(accounts, never()).existsByUsernameIgnoreCase(any());
    }

    @Test
    void acceptsTenUtf8BytesEvenWhenPasswordHasFewerThanTenCharacters() {
        String password = "é".repeat(5);
        ValueOperations<String, String> values = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        when(accounts.existsByUsernameIgnoreCase("alice")).thenReturn(false);
        when(accounts.save(any(Account.class))).thenAnswer(invocation -> {
            Account saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 1L);
            return saved;
        });
        when(passwordEncoder.encode(password)).thenReturn("encoded");

        AuthResponse response = service.register(new AuthRequests.Credentials("alice", password));

        assertEquals(Long.valueOf(1L), response.user().id());
        assertEquals("alice", response.user().username());
        verify(passwordEncoder).encode(password);
    }
}
