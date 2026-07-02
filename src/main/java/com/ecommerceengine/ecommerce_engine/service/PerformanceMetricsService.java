package com.ecommerceengine.ecommerce_engine.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

@Service
@Slf4j
public class PerformanceMetricsService {


    private final ConcurrentHashMap<String, List<Long>> metrics = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, AtomicLong> successCount = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, AtomicLong> failureCount = new ConcurrentHashMap<>();

    public void recordMetric(String methodName, String operationType, long durationMs, boolean success) {
        metrics.computeIfAbsent(methodName, k -> new ArrayList<>()).add(durationMs);
        if (success) {
            successCount.computeIfAbsent(methodName, k -> new AtomicLong(0)).incrementAndGet();
        } else {
            failureCount.computeIfAbsent(methodName, k -> new AtomicLong(0)).incrementAndGet();
        }
    }


    public Map<String, Object> getAggregatedReport() {
        Map<String, Object> report = new ConcurrentHashMap<>();
        report.put("totalMethodsTracked", metrics.size());
        report.put("totalInvocations",
                metrics.values().stream().mapToInt(List::size).sum());

        List<Map<String, Object>> methodStats = new ArrayList<>();
        for (var entry : metrics.entrySet()) {
            String method = entry.getKey();
            List<Long> durations = entry.getValue();
            if (durations.isEmpty()) continue;

            methodStats.add(Map.of(
                    "method", method,
                    "calls", durations.size(),
                    "avgMs", String.format("%.2f", durations.stream().mapToLong(Long::longValue).average().orElse(0)),
                    "minMs", durations.stream().mapToLong(Long::longValue).min().orElse(0),
                    "maxMs", durations.stream().mapToLong(Long::longValue).max().orElse(0),
                    "p95Ms", percentile(durations, 0.95),
                    "p99Ms", percentile(durations, 0.99),
                    "successes", successCount.getOrDefault(method, new AtomicLong(0)).get(),
                    "failures", failureCount.getOrDefault(method, new AtomicLong(0)).get()
            ));
        }


        methodStats.sort(Comparator.comparingDouble(m -> -Double.parseDouble(m.get("avgMs").toString())));

        report.put("methods", methodStats);
        report.put("top10Bottlenecks", methodStats.stream().limit(10).collect(Collectors.toList()));
        return report;
    }


    public Map<String, Object> getMethodStats(String methodName) {
        List<Long> durations = metrics.get(methodName);
        if (durations == null || durations.isEmpty()) {
            return Map.of("error", "لا توجد بيانات", "method", methodName);
        }
        return Map.of(
                "method", methodName,
                "calls", durations.size(),
                "avgMs", durations.stream().mapToLong(Long::longValue).average().orElse(0),
                "minMs", durations.stream().mapToLong(Long::longValue).min().orElse(0),
                "maxMs", durations.stream().mapToLong(Long::longValue).max().orElse(0),
                "p95Ms", percentile(durations, 0.95),
                "p99Ms", percentile(durations, 0.99)
        );
    }


    public void reset() {
        metrics.clear();
        successCount.clear();
        failureCount.clear();
        log.info("[METRICS] تم إعادة ضبط جميع المقاييس");
    }


    @Scheduled(fixedRate = 3600000)
    public void cleanupOldMetrics() {
        int before = metrics.size();
        metrics.entrySet().removeIf(e -> e.getValue().isEmpty());
        log.info("[METRICS] تنظيف دوري | قبل: {} | بعد: {}", before, metrics.size());
    }

    private long percentile(List<Long> sorted, double p) {
        if (sorted.isEmpty()) return 0;
        var sortedList = sorted.stream().sorted().collect(Collectors.toList());
        int index = (int) Math.ceil(p * sortedList.size()) - 1;
        return sortedList.get(Math.max(0, index));
    }
}
