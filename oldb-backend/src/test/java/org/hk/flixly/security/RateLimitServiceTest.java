package org.hk.flixly.security;

import org.hk.flixly.config.RateLimitProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RateLimitServiceTest {

    private RateLimitService rateLimitService;

    @BeforeEach
    void setUp() {
        RateLimitProperties properties = new RateLimitProperties();
        properties.setEnabled(true);
        properties.setWindowSeconds(60);
        properties.setAuthPerWindow(3);
        properties.setCommentPerWindow(2);
        properties.setSensitivePerWindow(1);
        rateLimitService = new RateLimitService(properties);
        rateLimitService.clear();
    }

    @Test
    void allowsUpToLimitThenBlocks() {
        assertTrue(rateLimitService.tryConsume(RateLimitService.Bucket.AUTH, "1.1.1.1"));
        assertTrue(rateLimitService.tryConsume(RateLimitService.Bucket.AUTH, "1.1.1.1"));
        assertTrue(rateLimitService.tryConsume(RateLimitService.Bucket.AUTH, "1.1.1.1"));
        assertFalse(rateLimitService.tryConsume(RateLimitService.Bucket.AUTH, "1.1.1.1"));
    }

    @Test
    void isolatesClientsAndBuckets() {
        assertTrue(rateLimitService.tryConsume(RateLimitService.Bucket.AUTH, "a"));
        assertTrue(rateLimitService.tryConsume(RateLimitService.Bucket.AUTH, "b"));
        assertTrue(rateLimitService.tryConsume(RateLimitService.Bucket.COMMENT, "a"));
        assertTrue(rateLimitService.tryConsume(RateLimitService.Bucket.COMMENT, "a"));
        assertFalse(rateLimitService.tryConsume(RateLimitService.Bucket.COMMENT, "a"));
        assertTrue(rateLimitService.tryConsume(RateLimitService.Bucket.AUTH, "a"));
    }

    @Test
    void disabledLimiterAlwaysAllows() {
        RateLimitProperties properties = new RateLimitProperties();
        properties.setEnabled(false);
        properties.setAuthPerWindow(1);
        RateLimitService disabled = new RateLimitService(properties);
        assertTrue(disabled.tryConsume(RateLimitService.Bucket.AUTH, "x"));
        assertTrue(disabled.tryConsume(RateLimitService.Bucket.AUTH, "x"));
    }
}
