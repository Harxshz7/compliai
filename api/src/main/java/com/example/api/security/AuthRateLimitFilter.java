package com.example.api.security;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import com.example.api.config.AuthRateLimitProperties;

/**
 * Fixed-window rate limit for the authentication endpoints, keyed by client
 * address. In-memory, so each API instance enforces its own budget.
 */
@Component
public class AuthRateLimitFilter extends OncePerRequestFilter {

    private static final int PURGE_THRESHOLD = 10_000;

    private final AuthRateLimitProperties properties;
    private final Map<String, Window> windows = new ConcurrentHashMap<>();

    public AuthRateLimitFilter(AuthRateLimitProperties properties) {
        this.properties = properties;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/auth/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        String key = request.getRemoteAddr();
        if (!tryAcquire(key)) {
            long retryAfter = secondsUntilReset(key);
            response.setStatus(429);
            response.setHeader("Retry-After", Long.toString(retryAfter));
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write(
                    "{\"error\":\"rate_limited\",\"message\":\"Too many authentication attempts\"}");
            return;
        }
        filterChain.doFilter(request, response);
    }

    private boolean tryAcquire(String key) {
        Instant now = Instant.now();
        AtomicBoolean allowed = new AtomicBoolean(false);
        windows.compute(key, (ignored, existing) -> {
            Window window = existing;
            if (window == null || !now.isBefore(window.start().plus(properties.getWindow()))) {
                window = new Window(now, new AtomicInteger(0));
            }
            allowed.set(window.count().incrementAndGet() <= properties.getMaxRequests());
            return window;
        });
        if (windows.size() > PURGE_THRESHOLD) {
            purgeExpired(now);
        }
        return allowed.get();
    }

    private long secondsUntilReset(String key) {
        Window window = windows.get(key);
        if (window == null) {
            return properties.getWindow().toSeconds();
        }
        long remaining = Duration.between(Instant.now(), window.start().plus(properties.getWindow())).toSeconds();
        return Math.max(remaining, 1);
    }

    private void purgeExpired(Instant now) {
        windows.entrySet().removeIf(entry ->
                !now.isBefore(entry.getValue().start().plus(properties.getWindow())));
    }

    private record Window(Instant start, AtomicInteger count) {
    }
}
