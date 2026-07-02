package com.ecommerceengine.ecommerce_engine.controller;

import com.ecommerceengine.ecommerce_engine.model.Product;
import com.ecommerceengine.ecommerce_engine.repository.ProductRepository;
import com.ecommerceengine.ecommerce_engine.service.CacheStampedePreventionService;
import com.ecommerceengine.ecommerce_engine.service.DistributedLockService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

@RestController
@RequestMapping("/api/distributed-lock-demo")
@RequiredArgsConstructor
@Slf4j
public class DistributedLockDemoController {

    private final DistributedLockService lockService;
    private final CacheStampedePreventionService stampedeService;
    private final ProductRepository productRepository;


    @GetMapping("/cache-stampede/{productId}")
    public ResponseEntity<?> simulateCacheStampede(
            @PathVariable Long productId,
            @RequestParam(defaultValue = "100") int concurrentUsers) throws InterruptedException {

        log.info("=== [DIST-LOCK-DEMO] بدء محاكاة Cache Stampede | منتج: {} | مستخدمين: {}",
                productId, concurrentUsers);

        ExecutorService executor = Executors.newFixedThreadPool(concurrentUsers);
        CountDownLatch ready = new CountDownLatch(concurrentUsers);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(concurrentUsers);

        AtomicInteger cacheHits = new AtomicInteger(0);
        AtomicInteger cacheMisses = new AtomicInteger(0);
        AtomicInteger dbHits = new AtomicInteger(0);
        AtomicInteger lockWaits = new AtomicInteger(0);

        long startTime = System.currentTimeMillis();

        for (int i = 0; i < concurrentUsers; i++) {
            executor.submit(() -> {
                try {
                    ready.countDown();
                    start.await();  


                    long t1 = System.currentTimeMillis();
                    Product p = stampedeService.getProductSafely(productId);
                    long t2 = System.currentTimeMillis();

                    if (p != null) {
                        if ((t2 - t1) < 5) {
                            cacheHits.incrementAndGet();
                        } else {
                            cacheMisses.incrementAndGet();
                            dbHits.incrementAndGet();
                        }
                    } else {
                        lockWaits.incrementAndGet();
                    }
                } catch (Exception e) {
                    log.error("[DIST-LOCK-DEMO] خطأ في الخيط: {}", e.getMessage());
                } finally {
                    done.countDown();
                }
            });
        }

        ready.await();
        start.countDown();  
        done.await(30, TimeUnit.SECONDS);
        executor.shutdown();

        long totalDuration = System.currentTimeMillis() - startTime;

        Product product = productRepository.findById(productId).orElse(null);

        Map<String, Object> result = new HashMap<>();
        result.put("productId", productId);
        result.put("concurrentUsers", concurrentUsers);
        result.put("totalDurationMs", totalDuration);
        result.put("cacheHits", cacheHits.get());
        result.put("cacheMisses", cacheMisses.get());
        result.put("dbHits", dbHits.get());
        result.put("lockTimeouts", lockWaits.get());
        result.put("throughputReqPerSec", String.format("%.2f", concurrentUsers * 1000.0 / totalDuration));
        result.put("stampedePrevented", dbHits.get() < concurrentUsers * 0.5);
        result.put("product", product);

        log.info("=== [DIST-LOCK-DEMO] النتائج | CacheHits: {} | DBHits: {} | المدة: {}ms",
                cacheHits.get(), dbHits.get(), totalDuration);

        return ResponseEntity.ok(result);
    }


    @GetMapping("/test/{lockKey}")
    public ResponseEntity<?> testDistributedLock(
            @PathVariable String lockKey,
            @RequestParam(defaultValue = "5") int concurrentUsers,
            @RequestParam(defaultValue = "2") int workSeconds) throws InterruptedException {

        log.info("=== [DIST-LOCK-DEMO] اختبار قفل: {} | مستخدمين: {} | عمل: {}s",
                lockKey, concurrentUsers, workSeconds);

        ExecutorService executor = Executors.newFixedThreadPool(concurrentUsers);
        CountDownLatch latch = new CountDownLatch(concurrentUsers);
        AtomicInteger enteredCritical = new AtomicInteger(0);
        AtomicInteger rejected = new AtomicInteger(0);

        long start = System.currentTimeMillis();

        for (int i = 0; i < concurrentUsers; i++) {
            final int userNum = i + 1;
            executor.submit(() -> {
                try {
                    String result = lockService.executeWithLock(
                            "demo:" + lockKey,
                            10, 30, TimeUnit.SECONDS,
                            () -> {
                                enteredCritical.incrementAndGet();
                                log.info("[THREAD-{}] 🔒 دخلت القسم الحرج", userNum);
                                try {
                                    Thread.sleep(workSeconds * 1000L);
                                } catch (InterruptedException e) {
                                    Thread.currentThread().interrupt();
                                }
                                log.info("[THREAD-{}] 🔓 أخرجت من القسم الحرج", userNum);
                                return "تم من قِبَل: " + userNum;
                            }
                    );
                    if (result == null) {
                        rejected.incrementAndGet();
                    }
                } finally {
                    latch.countDown();
                }
            });
        }

        latch.await(60, TimeUnit.SECONDS);
        executor.shutdown();
        long duration = System.currentTimeMillis() - start;

        Map<String, Object> response = new HashMap<>();
        response.put("lockKey", lockKey);
        response.put("concurrentUsers", concurrentUsers);
        response.put("enteredCriticalSection", enteredCritical.get());
        response.put("rejectedOrTimedOut", rejected.get());
        response.put("totalDurationMs", duration);
        response.put("serialExecution", enteredCritical.get() == 1 ||
                (duration >= (long) workSeconds * 1000L * enteredCritical.get()));

        return ResponseEntity.ok(response);
    }


    @GetMapping("/status/{lockKey}")
    public ResponseEntity<?> getLockStatus(@PathVariable String lockKey) {
        Map<String, Object> status = new HashMap<>();
        status.put("lockKey", lockKey);
        status.put("isLocked", lockService.isLocked(lockKey));
        status.put("redissonActive", true);
        return ResponseEntity.ok(status);
    }
}
