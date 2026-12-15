package org.hk.flixly.security;

import org.hk.flixly.config.RateLimitProperties;
import org.springframework.stereotype.Service;

import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Simple fixed-window rate limiter (in-memory). Suitable for single-instance deployments.
 */
@Service
public class RateLimitService {

    public enum Bucket {
        AUTH,
        COMMENT,
        SENSITIVE
    }

    private final RateLimitProperties properties;
    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();

    public RateLimitService(RateLimitProperties properties) {
        this.properties = properties;
    }

    public boolean tryConsume(Bucket bucket, String clientKey) {
        if (!properties.isEnabled()) {
            return true;
        }
        long now = System.currentTimeMillis();
        long windowMs = Math.max(1, properties.getWindowSeconds()) * 1000L;
        int limit = limitFor(bucket);
        String key = bucket.name() + ":" + clientKey;
        Window window = windows.compute(key, (ignored, existing) -> {
            if (existing == null || now - existing.startedAtMs >= windowMs) {
                return new Window(now, new AtomicInteger(0));
            }
            return existing;
        });
        int count = window.count.incrementAndGet();
        if (windows.size() > 10_000) {
            prune(now, windowMs);
        }
        return count <= limit;
    }

    int limitFor(Bucket bucket) {
        return switch (bucket) {
            case AUTH -> Math.max(1, properties.getAuthPerWindow());
            case COMMENT -> Math.max(1, properties.getCommentPerWindow());
            case SENSITIVE -> Math.max(1, properties.getSensitivePerWindow());
        };
    }

    public void clear() {
        windows.clear();
    }

    private void prune(long now, long windowMs) {
        Iterator<Map.Entry<String, Window>> it = windows.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, Window> entry = it.next();
            if (now - entry.getValue().startedAtMs >= windowMs * 2) {
                it.remove();
            }
        }
    }

    private static final class Window {
        private final long startedAtMs;
        private final AtomicInteger count;

        private Window(long startedAtMs, AtomicInteger count) {
            this.startedAtMs = startedAtMs;
            this.count = count;
        }
    }
}
