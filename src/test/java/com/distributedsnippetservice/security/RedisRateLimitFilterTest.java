package com.distributedsnippetservice.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

class RedisRateLimitFilterTest {
    private StringRedisTemplate redis;
    private RedisRateLimitFilter filter;

    @BeforeEach
    void setUp() {
        redis = mock(StringRedisTemplate.class);
        filter = new RedisRateLimitFilter(redis, new ObjectMapper(), Duration.ofMinutes(1));
    }

    @Test
    void rejectsOversizedBodyWhenContentLengthIsUnknown() throws Exception {
        MockHttpServletRequest request = request();
        request.setContent(new byte[750_001]);
        request.setContentLength(-1);
        MockHttpServletResponse response = new MockHttpServletResponse();
        boolean[] reachedChain = {false};

        filter.doFilter(request, response, (wrappedRequest, wrappedResponse) -> reachedChain[0] = true);

        assertEquals(413, response.getStatus());
        assertFalse(reachedChain[0]);
        verifyNoInteractions(redis);
    }

    @Test
    void replaysBufferedBodyToTheFilterChain() throws Exception {
        byte[] body = "small request".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        MockHttpServletRequest request = request();
        request.setContent(body);
        request.setContentLength(-1);
        MockHttpServletResponse response = new MockHttpServletResponse();
        doReturn(1L).when(redis).execute(any(DefaultRedisScript.class), anyList(), anyString());
        byte[][] forwardedBody = new byte[1][];

        filter.doFilter(request, response, (wrappedRequest, wrappedResponse) ->
                forwardedBody[0] = wrappedRequest.getInputStream().readAllBytes());

        assertArrayEquals(body, forwardedBody[0]);
    }

    private static MockHttpServletRequest request() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/snippets");
        request.setRemoteAddr("127.0.0.1");
        return request;
    }
}
