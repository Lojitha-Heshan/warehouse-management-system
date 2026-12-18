package com.scwms.analytics.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.scwms.analytics.client.SupplyChainAggregatorClient.AggregatedMetrics;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.Cache;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.Jackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import org.springframework.data.redis.serializer.StringRedisSerializer;

import java.time.Duration;

@Configuration
@EnableCaching
public class AnalyticsCacheConfig implements CachingConfigurer {

    public static final String METRICS_CACHE = "liveMetrics";

    private static final Logger log = LoggerFactory.getLogger(AnalyticsCacheConfig.class);

    @Bean
    public RedisCacheManager cacheManager(
            RedisConnectionFactory connectionFactory,
            ObjectMapper objectMapper,
            @Value("${scwms.cache.metrics-ttl:30s}") Duration metricsTtl,
            @Value("${scwms.cache.key-prefix:scwms:analytics:}") String keyPrefix
    ) {
        Jackson2JsonRedisSerializer<AggregatedMetrics> metricsSerializer =
                new Jackson2JsonRedisSerializer<>(objectMapper.copy(), AggregatedMetrics.class);

        RedisCacheConfiguration metricsConfig = RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(metricsTtl)
                .disableCachingNullValues()
                .prefixCacheNameWith(keyPrefix)
                .serializeKeysWith(RedisSerializationContext.SerializationPair.fromSerializer(new StringRedisSerializer()))
                .serializeValuesWith(RedisSerializationContext.SerializationPair.fromSerializer(metricsSerializer));

        return RedisCacheManager.builder(connectionFactory)
                .cacheDefaults(metricsConfig)
                .withCacheConfiguration(METRICS_CACHE, metricsConfig)
                .build();
    }

    @Override
    public CacheErrorHandler errorHandler() {
        return new CacheErrorHandler() {
            @Override
            public void handleCacheGetError(RuntimeException ex, Cache cache, Object key) {
                log.warn("Valkey GET failed for cache='{}' key='{}': {}", cacheName(cache), key, ex.getMessage());
            }

            @Override
            public void handleCachePutError(RuntimeException ex, Cache cache, Object key, Object value) {
                log.warn("Valkey PUT failed for cache='{}' key='{}': {}", cacheName(cache), key, ex.getMessage());
            }

            @Override
            public void handleCacheEvictError(RuntimeException ex, Cache cache, Object key) {
                log.warn("Valkey EVICT failed for cache='{}' key='{}': {}", cacheName(cache), key, ex.getMessage());
            }

            @Override
            public void handleCacheClearError(RuntimeException ex, Cache cache) {
                log.warn("Valkey CLEAR failed for cache='{}': {}", cacheName(cache), ex.getMessage());
            }

            private String cacheName(Cache cache) {
                return cache != null ? cache.getName() : "unknown";
            }
        };
    }
}