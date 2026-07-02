package com.ecommerceengine.ecommerce_engine.service;

import com.ecommerceengine.ecommerce_engine.model.Order;
import com.ecommerceengine.ecommerce_engine.model.Product;
import com.ecommerceengine.ecommerce_engine.model.User;
import com.ecommerceengine.ecommerce_engine.repository.ProductRepository;
import com.ecommerceengine.ecommerce_engine.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.File;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.lang.management.MemoryUsage;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

@Service
@RequiredArgsConstructor
@Slf4j
public class StressTestService {

    private final OrderService orderService;
    private final ProductRepository productRepository;
    private final UserRepository userRepository;

    private final ObjectMapper objectMapper = new ObjectMapper()
            .enable(SerializationFeature.INDENT_OUTPUT);


    public Map<String, Object> runFullStressTest(
            int concurrentUsers,
            int quantityPerUser,
            boolean usePessimisticLock) throws IOException, InterruptedException {

        String testId = "stress_test_" + LocalDateTime.now()
                .format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
        log.info("=== [STRESS-TEST] بدء اختبار {} | مستخدمين: {} | كمية: {} | قفل: {}",
                testId, concurrentUsers, quantityPerUser,
                usePessimisticLock ? "PESSIMISTIC" : "OPTIMISTIC");


        Map<String, Object> memBefore = getMemorySnapshot();
        long startCpuNs = getProcessCpuTime();


        Product product = productRepository.findById(1L).orElseThrow(
                () -> new RuntimeException("يجب إضافة منتج برقم 1 أولاً"));
        int initialStock = product.getStockQuantity();

        ensureUsersExist(concurrentUsers);


        ExecutorService executor = Executors.newFixedThreadPool(concurrentUsers);
        CountDownLatch ready = new CountDownLatch(concurrentUsers);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(concurrentUsers);

        List<Long> responseTimes = Collections.synchronizedList(new ArrayList<>());
        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger failureCount = new AtomicInteger(0);
        List<String> errors = Collections.synchronizedList(new ArrayList<>());

        long startTime = System.currentTimeMillis();

        for (int i = 0; i < concurrentUsers; i++) {
            final Long userId = (long) (i + 1);
            final Long productId = 1L;
            executor.submit(() -> {
                try {
                    ready.countDown();
                    start.await();

                    long t0 = System.nanoTime();
                    try {
                        orderService.createOrder(userId, productId, quantityPerUser, usePessimisticLock);
                        successCount.incrementAndGet();
                    } catch (Exception e) {
                        failureCount.incrementAndGet();
                        synchronized (errors) {
                            if (errors.size() < 5) {
                                errors.add(e.getMessage() != null ? e.getMessage() : "Unknown error");
                            }
                        }
                    }
                    long elapsedMs = (System.nanoTime() - t0) / 1_000_000;
                    responseTimes.add(elapsedMs);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    done.countDown();
                }
            });
        }

        ready.await();
        start.countDown();
        done.await(120, TimeUnit.SECONDS);
        executor.shutdown();
        executor.awaitTermination(5, TimeUnit.SECONDS);

        long totalDurationMs = System.currentTimeMillis() - startTime;


        Map<String, Object> memAfter = getMemorySnapshot();
        long cpuTimeMs = (getProcessCpuTime() - startCpuNs) / 1_000_000;

        Product finalProduct = productRepository.findById(1L).orElse(product);
        int finalStock = finalProduct.getStockQuantity();


        Map<String, Object> report = new LinkedHashMap<>();
        report.put("testId", testId);
        report.put("timestamp", LocalDateTime.now().toString());
        report.put("config", Map.of(
                "concurrentUsers", concurrentUsers,
                "quantityPerUser", quantityPerUser,
                "lockingStrategy", usePessimisticLock ? "PESSIMISTIC_WRITE" : "OPTIMISTIC_WITH_RETRY"
        ));
        report.put("results", Map.of(
                "totalAttempted", concurrentUsers,
                "successfulOrders", successCount.get(),
                "failedOrders", failureCount.get(),
                "successRate", String.format("%.2f%%",
                        (successCount.get() * 100.0) / concurrentUsers),
                "initialStock", initialStock,
                "finalStock", finalStock,
                "expectedSold", Math.min(concurrentUsers * quantityPerUser, initialStock),
                "oversellingDetected", finalStock < 0,
                "raceConditionProtected", (successCount.get() + finalStock) == initialStock
        ));
        report.put("performance", buildPerformanceStats(responseTimes, totalDurationMs));
        report.put("resources", Map.of(
                "memoryBeforeMB", memBefore.get("heapUsedMB"),
                "memoryAfterMB", memAfter.get("heapUsedMB"),
                "memoryDeltaMB", ((Number) memAfter.get("heapUsedMB")).longValue()
                        - ((Number) memBefore.get("heapUsedMB")).longValue(),
                "cpuTimeMs", cpuTimeMs,
                "heapMaxMB", memAfter.get("heapMaxMB")
        ));
        report.put("errors", errors);


        String reportDir = "stress-test-reports";
        Files.createDirectories(Paths.get(reportDir));
        String filename = reportDir + File.separator + testId + ".json";
        objectMapper.writeValue(new File(filename), report);
        report.put("reportFile", filename);

        log.info("=== [STRESS-TEST] اكتمل {} | نجاح: {} | فشل: {} | المدة: {}ms | التقرير: {}",
                testId, successCount.get(), failureCount.get(), totalDurationMs, filename);

        return report;
    }


    private Map<String, Object> buildPerformanceStats(List<Long> times, long totalDurationMs) {
        if (times.isEmpty()) {
            return Map.of("error", "no measurements");
        }
        List<Long> sorted = times.stream().sorted().collect(java.util.stream.Collectors.toList());

        long sum = sorted.stream().mapToLong(Long::longValue).sum();
        double avg = (double) sum / sorted.size();
        long min = sorted.get(0);
        long max = sorted.get(sorted.size() - 1);
        long p50 = sorted.get((int) (sorted.size() * 0.50));
        long p95 = sorted.get(Math.min((int) (sorted.size() * 0.95), sorted.size() - 1));
        long p99 = sorted.get(Math.min((int) (sorted.size() * 0.99), sorted.size() - 1));

        double throughput = (times.size() * 1000.0) / totalDurationMs;

        return Map.of(
                "totalDurationMs", totalDurationMs,
                "totalSamples", times.size(),
                "avgMs", String.format("%.2f", avg),
                "minMs", min,
                "maxMs", max,
                "p50Ms", p50,
                "p95Ms", p95,
                "p99Ms", p99,
                "throughputReqPerSec", String.format("%.2f", throughput)
        );
    }

    private Map<String, Object> getMemorySnapshot() {
        MemoryMXBean bean = ManagementFactory.getMemoryMXBean();
        MemoryUsage heap = bean.getHeapMemoryUsage();
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("heapUsedMB", heap.getUsed() / (1024 * 1024));
        snapshot.put("heapMaxMB", heap.getMax() / (1024 * 1024));
        snapshot.put("heapUsagePercent",
                String.format("%.2f", ((double) heap.getUsed() / heap.getMax()) * 100));
        return snapshot;
    }

    private long getProcessCpuTime() {
        return ManagementFactory.getOperatingSystemMXBean() instanceof com.sun.management.OperatingSystemMXBean osBean
                ? osBean.getProcessCpuTime()
                : 0L;
    }

    private void ensureUsersExist(int count) {
        for (int i = 1; i <= count; i++) {
            if (userRepository.findById((long) i).isEmpty()) {
                User u = new User();
                u.setUsername("stress_user_" + i);
                u.setEmail("stress" + i + "@test.com");
                u.setPassword("pass123");
                u.setBalance(10000.0);
                userRepository.save(u);
            }
        }
    }
}
