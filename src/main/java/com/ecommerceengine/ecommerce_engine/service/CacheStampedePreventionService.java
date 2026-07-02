package com.ecommerceengine.ecommerce_engine.service;

import com.ecommerceengine.ecommerce_engine.model.Product;
import com.ecommerceengine.ecommerce_engine.repository.ProductRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

@Service
@RequiredArgsConstructor
@Slf4j
public class CacheStampedePreventionService {

    private final DistributedLockService lockService;
    private final RedisTemplate<String, Object> redisTemplate;
    private final ProductRepository productRepository;

    private static final String LOCK_PREFIX = "lock:cache:product:";
    private static final Duration LOCK_WAIT = Duration.ofSeconds(2);
    private static final Duration LOCK_LEASE = Duration.ofSeconds(10);


    public Product getProductSafely(Long productId) {
        String cacheKey = "products::" + productId;
        String lockKey = LOCK_PREFIX + productId;


        Object cached = redisTemplate.opsForValue().get(cacheKey);
        if (cached instanceof Product p) {
            log.debug("[CACHE-STAMPEDE] ✅ Cache HIT للمنتج {}", productId);
            return p;
        }

        log.info("[CACHE-STAMPEDE] ⚠️ Cache MISS للمنتج {} — محاولة الحصول على القفل", productId);


        Product result = lockService.executeWithLock(
                lockKey,
                LOCK_WAIT.toMillis(),
                LOCK_LEASE.toMillis(),
                TimeUnit.MILLISECONDS,
                () -> {

                    Object recheck = redisTemplate.opsForValue().get(cacheKey);
                    if (recheck instanceof Product existing) {
                        log.info("[CACHE-STAMPEDE] 🔄 تم ملء الكاش من قِبَل عقدة أخرى — إعادة من الكاش");
                        return existing;
                    }


                    log.info("[CACHE-STAMPEDE] 🔒 الخيط الفائز يجلب من DB ويملأ الكاش");
                    Optional<Product> dbProduct = productRepository.findById(productId);
                    if (dbProduct.isEmpty()) {
                        return null;
                    }
                    Product product = dbProduct.get();


                    redisTemplate.opsForValue().set(cacheKey, product, Duration.ofMinutes(30));
                    log.info("[CACHE-STAMPEDE] 💾 تم تخزين المنتج {} في الكاش", productId);
                    return product;
                }
        );

        if (result == null) {
            log.warn("[CACHE-STAMPEDE] ❌ لم نتمكن من جلب المنتج {} — القفل مشغول", productId);

            return productRepository.findById(productId)
                    .orElseThrow(() -> new RuntimeException("المنتج غير موجود: " + productId));
        }

        return result;
    }


    public <T> T executeWithStampedePrevention(String resourceKey,
                                               Supplier<T> cacheRead,
                                               Supplier<T> dbRead,
                                               java.util.function.Consumer<T> cacheWrite,
                                               Duration ttl) {

        T cached = cacheRead.get();
        if (cached != null) {
            return cached;
        }


        return lockService.executeWithLockOrDefault(
                LOCK_PREFIX + resourceKey,
                LOCK_WAIT.toMillis(),
                LOCK_LEASE.toMillis(),
                TimeUnit.MILLISECONDS,
                () -> {

                    T recheck = cacheRead.get();
                    if (recheck != null) {
                        return recheck;
                    }

                    T fresh = dbRead.get();
                    if (fresh != null) {
                        cacheWrite.accept(fresh);
                    }
                    return fresh;
                },
                dbRead.get()  
        );
    }
}
