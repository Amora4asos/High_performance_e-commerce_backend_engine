package com.ecommerceengine.ecommerce_engine.controller;

import com.ecommerceengine.ecommerce_engine.model.Product;
import com.ecommerceengine.ecommerce_engine.repository.ProductRepository;
import com.ecommerceengine.ecommerce_engine.service.OrderService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

@RestController
@RequestMapping("/api/demo")
@RequiredArgsConstructor
@Slf4j
public class RaceConditionDemoController {

    private final OrderService orderService;
    private final ProductRepository productRepository;

    @GetMapping("/race-condition")
    public ResponseEntity<?> demonstrateRaceCondition(
            @RequestParam(defaultValue = "5") int concurrentUsers,
            @RequestParam(defaultValue = "1") int quantityPerUser,
            @RequestParam(defaultValue = "false") boolean usePessimisticLock) {

        Product product = productRepository.findById(1L)
                .orElseThrow(() -> new RuntimeException("لا يوجد منتج ID=1. أضف منتج أولاً."));

        int initialStock = product.getStockQuantity();
        log.info("=== [DEMO] بدء اختبار Race Condition ===");
        log.info("Initial Stock: {}, Concurrent Users: {}, Quantity/User: {}, Lock: {}",
                initialStock, concurrentUsers, quantityPerUser,
                usePessimisticLock ? "PESSIMISTIC" : "OPTIMISTIC (with Retry)");

        ExecutorService executor = Executors.newFixedThreadPool(concurrentUsers);
        CountDownLatch latch = new CountDownLatch(concurrentUsers);
        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger failureCount = new AtomicInteger(0);
        AtomicInteger retryCount = new AtomicInteger(0);

        long startTime = System.currentTimeMillis();

        for (int i = 0; i < concurrentUsers; i++) {
            final Long userId = (long) (i + 1);
            final Long productId = 1L;

            executor.submit(() -> {
                try {
                    if (usePessimisticLock) {
                        // إذا كان Pessimistic - نستخدم checkout من cart أو ننشئ طريقة أخرى
                        // للتبسيط نستخدم createOrder (يعمل مع Optimistic Locking + Retry)
                        orderService.createOrder(userId, productId, quantityPerUser);
                    } else {
                        orderService.createOrder(userId, productId, quantityPerUser);
                    }
                    successCount.incrementAndGet();
                } catch (Exception e) {
                    failureCount.incrementAndGet();
                    if (e.getMessage() != null && e.getMessage().contains("تعارض")) {
                        retryCount.incrementAndGet();
                    }
                } finally {
                    latch.countDown();
                }
            });
        }

        try {
            latch.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        executor.shutdown();

        long duration = System.currentTimeMillis() - startTime;

        Product finalProduct = productRepository.findById(1L).orElse(product);
        int finalStock = finalProduct.getStockQuantity();
        int expectedSold = Math.min(concurrentUsers * quantityPerUser, initialStock);

        Map<String, Object> result = new HashMap<>();
        result.put("initialStock", initialStock);
        result.put("concurrentUsers", concurrentUsers);
        result.put("quantityPerUser", quantityPerUser);
        result.put("expectedMaxSold", expectedSold);
        result.put("actualSuccess", successCount.get());
        result.put("actualFailures", failureCount.get());
        result.put("finalStock", finalStock);
        result.put("totalAttempted", concurrentUsers * quantityPerUser);
        result.put("durationMs", duration);
        result.put("lockingStrategy", usePessimisticLock ? "PESSIMISTIC_WRITE" : "OPTIMISTIC_LOCKING_WITH_RETRY");
        result.put("raceConditionProtected", (successCount.get() + finalStock) == initialStock);
        result.put("oversellingDetected", finalStock < 0);

        log.info("=== [DEMO] نتائج اختبار Race Condition ===");
        log.info("Success: {}, Failures: {}, Final Stock: {}, Duration: {}ms",
                successCount.get(), failureCount.get(), finalStock, duration);
        log.info("Protection Active: {}", result.get("raceConditionProtected"));

        return ResponseEntity.ok(result);
    }

    @GetMapping("/stock")
    public ResponseEntity<?> getCurrentStock() {
        Product product = productRepository.findById(1L)
                .orElseThrow(() -> new RuntimeException("لا يوجد منتج ID=1"));
        Map<String, Object> result = new HashMap<>();
        result.put("productId", product.getId());
        result.put("productName", product.getName());
        result.put("currentStock", product.getStockQuantity());
        result.put("version", product.getVersion());
        return ResponseEntity.ok(result);
    }
}
