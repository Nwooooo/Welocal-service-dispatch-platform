package com.johnprice.dispatch.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory login throttling keyed by username + client IP.
 * Single-instance deployments are covered; when scaling out, move the
 * counters to Redis (already in the docker profile) behind this interface.
 */
@Component
public class LoginAttemptLimiter {

    private record Attempts(int failures, Instant windowStart, Instant lockedUntil) {
    }

    private final int maxFailures;
    private final Duration window;
    private final Duration lockDuration;
    private final Map<String, Attempts> attempts = new ConcurrentHashMap<>();

    public LoginAttemptLimiter(
            @Value("${app.security.login-max-failures:5}") int maxFailures,
            @Value("${app.security.login-window-minutes:15}") long windowMinutes,
            @Value("${app.security.login-lock-minutes:15}") long lockMinutes) {
        this.maxFailures = maxFailures;
        this.window = Duration.ofMinutes(windowMinutes);
        this.lockDuration = Duration.ofMinutes(lockMinutes);
    }

    public boolean isLocked(String key) {
        Attempts a = attempts.get(key);
        return a != null && a.lockedUntil() != null && Instant.now().isBefore(a.lockedUntil());
    }

    public void recordFailure(String key) {
        Instant now = Instant.now();
        attempts.compute(key, (k, a) -> {
            if (a == null || now.isAfter(a.windowStart().plus(window))) {
                return new Attempts(1, now, null);
            }
            int failures = a.failures() + 1;
            Instant lockedUntil = failures >= maxFailures ? now.plus(lockDuration) : a.lockedUntil();
            return new Attempts(failures, a.windowStart(), lockedUntil);
        });
    }

    public void recordSuccess(String key) {
        attempts.remove(key);
    }
}
