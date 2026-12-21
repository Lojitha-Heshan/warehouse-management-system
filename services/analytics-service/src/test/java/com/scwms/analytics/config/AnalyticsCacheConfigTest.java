package com.scwms.analytics.config;

import org.junit.jupiter.api.Test;
import org.springframework.cache.Cache;
import org.springframework.cache.concurrent.ConcurrentMapCache;
import org.springframework.cache.interceptor.CacheErrorHandler;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

class AnalyticsCacheConfigTest {

    @Test
    void errorHandler_handlesAllCacheFailureCallbacksGracefully() {
        CacheErrorHandler handler = new AnalyticsCacheConfig().errorHandler();
        Cache cache = new ConcurrentMapCache(AnalyticsCacheConfig.METRICS_CACHE);
        RuntimeException ex = new RuntimeException("Valkey down");

        assertDoesNotThrow(() -> handler.handleCacheGetError(ex, cache, "live"));
        assertDoesNotThrow(() -> handler.handleCachePutError(ex, cache, "live", "val"));
        assertDoesNotThrow(() -> handler.handleCacheEvictError(ex, cache, "live"));
        assertDoesNotThrow(() -> handler.handleCacheClearError(ex, cache));
        assertDoesNotThrow(() -> handler.handleCacheGetError(ex, null, "live"));
    }
}
