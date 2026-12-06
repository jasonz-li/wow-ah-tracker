package com.ahtracker.config;

import com.ahtracker.export.PriceExportResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.cache.RedisCacheManagerBuilderCustomizer;
import org.springframework.cache.Cache;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.serializer.Jackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;

import java.time.Duration;

/**
 * Redis cache setup.
 *
 * {@code @EnableCaching} is the main switch: without it, Spring ignores every
 * {@code @Cacheable} / {@code @CacheEvict} in the app.
 */
@Configuration
@EnableCaching
public class CacheConfig implements CachingConfigurer {

    /** Name of the cache holding the bulk price export. Used by @Cacheable and @CacheEvict. */
    public static final String PRICE_EXPORT = "priceExport";

    private static final Logger log = LoggerFactory.getLogger(CacheConfig.class);

    /**
     * Store the export in Redis as JSON (readable with redis-cli, and not tied to
     * Java's own binary format), using Spring's ObjectMapper so dates work the same
     * as in our API responses.
     *
     * transactionAware(): a @CacheEvict inside a @Transactional method only happens
     * AFTER the transaction commits. Otherwise a request arriving in between could
     * re-cache the OLD prices right before the new ones are committed.
     */
    @Bean
    RedisCacheManagerBuilderCustomizer redisCacheCustomizer(ObjectMapper objectMapper) {
        RedisCacheConfiguration exportConfig = RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(Duration.ofHours(1))
                .disableCachingNullValues()
                .serializeValuesWith(SerializationPair.fromSerializer(
                        new Jackson2JsonRedisSerializer<>(objectMapper, PriceExportResponse.class)));

        return builder -> builder
                .withCacheConfiguration(PRICE_EXPORT, exportConfig)
                .transactionAware();
    }

    /**
     * If Redis is down, don't fail the request: log it and fall back to the database.
     * The cache is a speed-up, not something the app should depend on.
     */
    @Override
    public CacheErrorHandler errorHandler() {
        return new CacheErrorHandler() {
            @Override
            public void handleCacheGetError(RuntimeException e, Cache cache, Object key) {
                log.warn("Cache read failed ({}), using the database instead: {}", cache.getName(), e.getMessage());
            }

            @Override
            public void handleCachePutError(RuntimeException e, Cache cache, Object key, Object value) {
                log.warn("Cache write failed ({}): {}", cache.getName(), e.getMessage());
            }

            @Override
            public void handleCacheEvictError(RuntimeException e, Cache cache, Object key) {
                log.warn("Cache evict failed ({}): {}", cache.getName(), e.getMessage());
            }

            @Override
            public void handleCacheClearError(RuntimeException e, Cache cache) {
                log.warn("Cache clear failed ({}): {}", cache.getName(), e.getMessage());
            }
        };
    }
}
