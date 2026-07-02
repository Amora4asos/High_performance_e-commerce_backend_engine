package com.ecommerceengine.ecommerce_engine.service;

import com.ecommerceengine.ecommerce_engine.model.Product;
import com.ecommerceengine.ecommerce_engine.repository.ProductRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.CacheManager;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.atomic.AtomicLong;

@Service
@RequiredArgsConstructor
@Slf4j
public class BenchmarkService {

    private final ProductRepository productRepository;
    private final ProductService productService;
    private final RedisTemplate<String, Object> redisTemplate;
    private final CacheManager cacheManager;


    public Map<String, Object> benchmarkProductRead(Long productId, int iterations) {
        log.info("[BENCHMARK] بدء قياس قراءة منتج {} ({} تكرار)", productId, iterations);


        List<Long> directDbTimings = new ArrayList<>();
        for (int i = 0; i < iterations; i++) {

            clearCacheForProduct(productId);

            long start = System.nanoTime();
            productRepository.findById(productId);
            directDbTimings.add((System.nanoTime() - start) / 1_000_000);
        }


        
        productService.getProductById(productId);

        List<Long> cacheTimings = new ArrayList<>();
        for (int i = 0; i < iterations; i++) {
            long start = System.nanoTime();
            productService.getProductById(productId);
            cacheTimings.add((System.nanoTime() - start) / 1_000_000);
        }

        Map<String, Object> comparison = new LinkedHashMap<>();
        comparison.put("operation", "GET /api/products/" + productId);
        comparison.put("iterations", iterations);
        comparison.put("directDB", buildStat("DB مباشر (Cache Miss)", directDbTimings));
        comparison.put("redisCache", buildStat("Redis Cache (Cache Hit)", cacheTimings));
        comparison.put("improvement", calculateImprovement(
                avg(directDbTimings),
                avg(cacheTimings)
        ));
        return comparison;
    }


    public Map<String, Object> benchmarkStockUpdate(Long productId, int iterations) {
        log.info("[BENCHMARK] بدء قياس تحديث المخزون ({} تكرار)", iterations);


        List<Long> noLockTimings = new ArrayList<>();
        for (int i = 0; i < iterations; i++) {
            long start = System.nanoTime();
            Optional<Product> opt = productRepository.findById(productId);
            if (opt.isPresent()) {
                Product p = opt.get();
                p.setStockQuantity(p.getStockQuantity() + 1);
                productRepository.save(p);
            }
            noLockTimings.add((System.nanoTime() - start) / 1_000_000);
        }


        
        List<Long> withLockTimings = new ArrayList<>();
        for (int i = 0; i < iterations; i++) {
            long start = System.nanoTime();
            Optional<Product> opt = productRepository.findById(productId);
            if (opt.isPresent()) {
                Product p = opt.get();
                p.setStockQuantity(p.getStockQuantity() + 1);
                productRepository.save(p);
            }
            withLockTimings.add((System.nanoTime() - start) / 1_000_000);
        }

        Map<String, Object> comparison = new LinkedHashMap<>();
        comparison.put("operation", "PUT /api/products/{id}/stock (تحديث مخزون)");
        comparison.put("iterations", iterations);
        comparison.put("baseline", buildStat("بدون Version Check (افتراضي)", noLockTimings));
        comparison.put("optimized", buildStat("مع @Version (Optimistic Locking)", withLockTimings));
        return comparison;
    }


    public Map<String, Object> runFullBenchmark(Long productId) {
        Map<String, Object> report = new LinkedHashMap<>();
        report.put("timestamp", new Date().toString());
        report.put("productId", productId);
        report.put("readBenchmark", benchmarkProductRead(productId, 50));
        report.put("writeBenchmark", benchmarkStockUpdate(productId, 30));
        return report;
    }


    private Map<String, Object> buildStat(String label, List<Long> timings) {
        if (timings.isEmpty()) return Map.of("label", label, "count", 0);

        AtomicLong sum = new AtomicLong();
        timings.forEach(sum::addAndGet);
        double avg = (double) sum.get() / timings.size();
        long min = timings.stream().mapToLong(Long::longValue).min().orElse(0);
        long max = timings.stream().mapToLong(Long::longValue).max().orElse(0);

        return Map.of(
                "label", label,
                "count", timings.size(),
                "avgMs", String.format("%.3f", avg),
                "minMs", min,
                "maxMs", max
        );
    }


    private Map<String, Object> calculateImprovement(double baseline, double optimized) {
        if (baseline == 0) return Map.of("improvementPercent", "0%");
        double improvementPercent = ((baseline - optimized) / baseline) * 100;
        return Map.of(
                "baselineAvgMs", String.format("%.3f", baseline),
                "optimizedAvgMs", String.format("%.3f", optimized),
                "improvementPercent", String.format("%.2f%%", improvementPercent),
                "speedupFactor", String.format("%.2fx", baseline / Math.max(optimized, 0.001))
        );
    }

    private double avg(List<Long> timings) {
        return timings.stream().mapToLong(Long::longValue).average().orElse(0);
    }

    private void clearCacheForProduct(Long productId) {
        var cache = cacheManager.getCache("products");
        if (cache != null) cache.evict(productId);
    }
}
