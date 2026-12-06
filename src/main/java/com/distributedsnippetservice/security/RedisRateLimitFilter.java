package com.distributedsnippetservice.security;

import com.distributedsnippetservice.common.ApiError;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

public class RedisRateLimitFilter extends OncePerRequestFilter {
    private static final long MAX_JSON_BODY_BYTES = 750_000;
    private static final DefaultRedisScript<Long> INCREMENT_WITH_TTL = new DefaultRedisScript<>(
            "local count = redis.call('INCR', KEYS[1]); " +
                    "if count == 1 then redis.call('EXPIRE', KEYS[1], ARGV[1]); end; " +
                    "return count;",
            Long.class);

    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;
    private final Duration window;

    public RedisRateLimitFilter(StringRedisTemplate redis, ObjectMapper objectMapper, Duration window) {
        this.redis = redis;
        this.objectMapper = objectMapper;
        this.window = window;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if ("/api/health".equals(request.getRequestURI())
                || !request.getRequestURI().startsWith("/api/")
                || "OPTIONS".equals(request.getMethod())) {
            chain.doFilter(request, response);
            return;
        }
        byte[] requestBody = request.getInputStream().readNBytes((int) MAX_JSON_BODY_BYTES + 1);
        if (requestBody.length > MAX_JSON_BODY_BYTES) {
            response.setStatus(HttpStatus.PAYLOAD_TOO_LARGE.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding("UTF-8");
            objectMapper.writeValue(response.getOutputStream(), new ApiError("Request body is too large."));
            return;
        }
        request = new BufferedBodyRequest(request, requestBody);
        int limit = limitFor(request);
        String bucket = bucketFor(request);
        String key = "snippet:rate:" + request.getRemoteAddr() + ":" + bucket;
        Long count = redis.execute(INCREMENT_WITH_TTL, java.util.List.of(key), Long.toString(window.toSeconds()));
        if (count == null) {
            throw new ServletException("Rate limit service did not return a counter value.");
        }
        if (count > limit) {
            response.setStatus(HttpServletResponse.SC_TOO_MANY_REQUESTS);
            response.setHeader("Retry-After", Long.toString(window.toSeconds()));
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding("UTF-8");
            objectMapper.writeValue(response.getOutputStream(),
                    new ApiError("Too many requests. Please wait and try again."));
            return;
        }
        chain.doFilter(request, response);
    }

    private static String bucketFor(HttpServletRequest request) {
        String path = request.getRequestURI();
        if (path.startsWith("/api/auth/")) return "auth";
        if ("GET".equals(request.getMethod())) return "read";
        return "write";
    }

    private static int limitFor(HttpServletRequest request) {
        return switch (bucketFor(request)) {
            case "auth" -> 12;
            case "write" -> 30;
            default -> 180;
        };
    }

    private static final class BufferedBodyRequest extends HttpServletRequestWrapper {
        private final byte[] body;
        private final ServletInputStream inputStream;
        private BufferedReader reader;

        private BufferedBodyRequest(HttpServletRequest request, byte[] body) {
            super(request);
            this.body = body;
            ByteArrayInputStream input = new ByteArrayInputStream(body);
            this.inputStream = new ServletInputStream() {
                @Override
                public int read() {
                    return input.read();
                }

                @Override
                public boolean isFinished() {
                    return input.available() == 0;
                }

                @Override
                public boolean isReady() {
                    return true;
                }

                @Override
                public void setReadListener(ReadListener readListener) {
                    try {
                        if (!isFinished()) readListener.onDataAvailable();
                        if (isFinished()) readListener.onAllDataRead();
                    } catch (IOException exception) {
                        readListener.onError(exception);
                    }
                }
            };
        }

        @Override
        public ServletInputStream getInputStream() {
            return inputStream;
        }

        @Override
        public BufferedReader getReader() throws IOException {
            if (reader != null) return reader;
            Charset charset = getCharacterEncoding() == null
                    ? StandardCharsets.ISO_8859_1
                    : Charset.forName(getCharacterEncoding());
            reader = new BufferedReader(new InputStreamReader(inputStream, charset));
            return reader;
        }

        @Override
        public int getContentLength() {
            return body.length;
        }

        @Override
        public long getContentLengthLong() {
            return body.length;
        }
    }
}
