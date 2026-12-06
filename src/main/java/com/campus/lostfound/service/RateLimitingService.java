package com.campus.lostfound.service;

import com.campus.lostfound.exception.RateLimitExceededException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class RateLimitingService {

    private final Map<String, Deque<Instant>> requestWindows = new ConcurrentHashMap<>();
    private final boolean enabled;
    private final int maxAuthAttempts;
    private final int windowSeconds;

    public RateLimitingService(
            @Value("${app.rate-limit.enabled:true}") boolean enabled,
            @Value("${app.rate-limit.max-attempts:20}") int maxAuthAttempts,
            @Value("${app.rate-limit.window-seconds:300}") int windowSeconds) {
        this.enabled = enabled;
        this.maxAuthAttempts = Math.max(1, maxAuthAttempts);
        this.windowSeconds = Math.max(10, windowSeconds);
    }

    public void checkLimit(String bucketKey) {
        checkLimit(bucketKey, maxAuthAttempts, windowSeconds);
    }

    public void checkLimit(String bucketKey, int limit, int windowSecs) {
        if (!enabled || bucketKey == null || bucketKey.isBlank()) {
            return;
        }
        Instant now = Instant.now();
        Instant cutoff = now.minusSeconds(windowSecs);
        Deque<Instant> timestamps = requestWindows.computeIfAbsent(bucketKey, k -> new ArrayDeque<>());

        synchronized (timestamps) {
            while (!timestamps.isEmpty() && timestamps.peekFirst().isBefore(cutoff)) {
                timestamps.pollFirst();
            }
            if (timestamps.size() >= limit) {
                throw new RateLimitExceededException(
                        "Too many attempts. Please wait a few minutes before trying again.");
            }
            timestamps.addLast(now);
        }
    }
}
