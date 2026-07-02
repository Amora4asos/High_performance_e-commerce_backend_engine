package com.ecommerceengine.ecommerce_engine.controller;

import com.ecommerceengine.ecommerce_engine.config.RedisCacheConfig;
import com.ecommerceengine.ecommerce_engine.service.ProductService;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/demo/cache")
@RequiredArgsConstructor
public class CacheDemoController {

    private final ProductService productService;
    private final CacheManager cacheManager;

    @GetMapping("/product/{id}")
    public ResponseEntity<Map<String, Object>> demonstrateProductCache(@PathVariable Long id) {
        long firstCallMs = timed(() -> productService.getProductById(id));
        long secondCallMs = timed(() -> productService.getProductById(id));

        Cache cache = cacheManager.getCache(RedisCacheConfig.CACHE_PRODUCTS);
        boolean cachedInRedis = cache != null && cache.get(id) != null;

        Map<String, Object> result = new HashMap<>();
        result.put("productId", id);
        result.put("firstCallMs", firstCallMs);
        result.put("secondCallMs", secondCallMs);
        result.put("cacheBackend", "Redis (spring.cache.type=redis)");
        result.put("cacheName", RedisCacheConfig.CACHE_PRODUCTS);
        result.put("entryPresentInRedis", cachedInRedis);
        result.put("explanation",
                "الاستدعاء الأول يُسجّل 'Database Hit' في السجلات. الثاني يُقرأ من Redis إن لم يُمسح الكاش.");
        return ResponseEntity.ok(result);
    }

    @GetMapping("/popular")
    public ResponseEntity<Map<String, Object>> demonstratePopularProductsCache() {
        long firstCallMs = timed(() -> productService.getPopularProducts());
        long secondCallMs = timed(() -> productService.getPopularProducts());

        Map<String, Object> result = new HashMap<>();
        result.put("firstCallMs", firstCallMs);
        result.put("secondCallMs", secondCallMs);
        result.put("cacheName", RedisCacheConfig.CACHE_POPULAR_PRODUCTS);
        result.put("explanation", "قائمة المنتجات الأكثر طلباً تُخزَّن في Redis لتقليل استعلامات DB المتكررة.");
        return ResponseEntity.ok(result);
    }

    @DeleteMapping("/product/{id}")
    public ResponseEntity<Map<String, Object>> evictProductCache(@PathVariable Long id) {
        productService.clearProductCache(id);
        Map<String, Object> result = new HashMap<>();
        result.put("productId", id);
        result.put("evicted", true);
        result.put("message", "تم مسح المنتج من Redis — الطلب التالي سيُحمّل من قاعدة البيانات.");
        return ResponseEntity.ok(result);
    }

    private long timed(Runnable action) {
        long start = System.nanoTime();
        action.run();
        return (System.nanoTime() - start) / 1_000_000;
    }
}
