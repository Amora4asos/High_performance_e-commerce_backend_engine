package com.ecommerceengine.ecommerce_engine.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.serializer.GenericJacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import org.springframework.data.redis.serializer.StringRedisSerializer;

import java.time.Duration;
import java.util.Map;

@Configuration
public class RedisCacheConfig {

    public static final String CACHE_PRODUCTS = "products";
    public static final String CACHE_POPULAR_PRODUCTS = "popular-products";

    @Value("${app.cache.products-ttl-minutes:30}")
    private long productsTtlMinutes;

    @Value("${app.cache.popular-products-ttl-minutes:15}")
    private long popularProductsTtlMinutes;

    /**
     * RedisTemplate<String, Object> — يُستخدم من قبل CacheStampedePreventionService
     * للـ operations المباشرة (get / set / opsForValue) على Redis.
     * بدون هذا الـ bean يفشل التطبيق عند البدء بـ:
     *   "No qualifying bean of type 'RedisTemplate<String, Object>' available"
     */
    @Bean
    public RedisTemplate<String, Object> redisTemplate(RedisConnectionFactory connectionFactory) {
        RedisTemplate<String, Object> template = new RedisTemplate<>();
        template.setConnectionFactory(connectionFactory);

        StringRedisSerializer keySerializer = new StringRedisSerializer();
        // GenericJacksonJsonRedisSerializer (Spring Data Redis 4.0+) — يستخدم Jackson 3 (tools.jackson) داخلياً
        GenericJacksonJsonRedisSerializer valueSerializer =
                GenericJacksonJsonRedisSerializer.builder().build();

        template.setKeySerializer(keySerializer);
        template.setHashKeySerializer(keySerializer);
        template.setValueSerializer(valueSerializer);
        template.setHashValueSerializer(valueSerializer);

        template.afterPropertiesSet();
        return template;
    }

    @Bean
    public RedisCacheManager cacheManager(RedisConnectionFactory connectionFactory) {
        RedisCacheConfiguration defaultConfig = baseConfig(productsTtlMinutes);

        RedisCacheConfiguration popularConfig = baseConfig(popularProductsTtlMinutes);

        return RedisCacheManager.builder(connectionFactory)
                .cacheDefaults(defaultConfig)
                .withInitialCacheConfigurations(Map.of(
                        CACHE_PRODUCTS, defaultConfig,
                        CACHE_POPULAR_PRODUCTS, popularConfig
                ))
                .transactionAware()
                .build();
    }

    private RedisCacheConfiguration baseConfig(long ttlMinutes) {
        return RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(Duration.ofMinutes(ttlMinutes))
                .disableCachingNullValues()
                .serializeKeysWith(RedisSerializationContext.SerializationPair
                        .fromSerializer(new StringRedisSerializer()))
                .serializeValuesWith(RedisSerializationContext.SerializationPair
                        .fromSerializer(GenericJacksonJsonRedisSerializer.builder().build()));
    }
}
