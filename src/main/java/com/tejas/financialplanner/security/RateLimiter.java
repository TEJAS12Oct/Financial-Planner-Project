package com.tejas.financialplanner.security;

import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** In-memory token buckets per key. Limits apply per instance. */
final class RateLimiter {

    static final Duration IDLE = Duration.ofMinutes(30);
    static final Duration CLEANUP_INTERVAL = Duration.ofMinutes(10);

    private static final class Bucket {
        private double tokens;
        private long updatedNanos;
        private long lastSeenMillis;
    }

    private final double tokensPerSecond;
    private final int burst;
    private final Clock clock;
    private final Map<String, Bucket> buckets = new ConcurrentHashMap<>();
    private volatile long lastCleanupMillis;

    RateLimiter(int requestsPerMinute, int burst, Clock clock) {
        this.tokensPerSecond = requestsPerMinute / 60.0;
        this.burst = burst;
        this.clock = clock;
        this.lastCleanupMillis = clock.millis();
    }

    boolean allow(String key) {
        long nowMillis = clock.millis();
        cleanup(nowMillis);
        Bucket bucket = buckets.computeIfAbsent(key, k -> {
            Bucket created = new Bucket();
            created.tokens = burst;
            created.updatedNanos = nowMillis * 1_000_000L;
            return created;
        });
        synchronized (bucket) {
            long nowNanos = nowMillis * 1_000_000L;
            double elapsed = (nowNanos - bucket.updatedNanos) / 1e9;
            bucket.tokens = Math.min(burst, bucket.tokens + Math.max(elapsed, 0) * tokensPerSecond);
            bucket.updatedNanos = nowNanos;
            bucket.lastSeenMillis = nowMillis;
            if (bucket.tokens >= 1) {
                bucket.tokens -= 1;
                return true;
            }
            return false;
        }
    }

    int size() {
        return buckets.size();
    }

    private void cleanup(long nowMillis) {
        if (nowMillis - lastCleanupMillis < CLEANUP_INTERVAL.toMillis()) {
            return;
        }
        lastCleanupMillis = nowMillis;
        buckets.entrySet().removeIf(e -> nowMillis - e.getValue().lastSeenMillis > IDLE.toMillis());
    }
}
