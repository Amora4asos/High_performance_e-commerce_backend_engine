package com.ecommerceengine.ecommerce_engine.controller;

import com.ecommerceengine.ecommerce_engine.service.BenchmarkService;
import com.ecommerceengine.ecommerce_engine.service.PerformanceMetricsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/benchmark")
@RequiredArgsConstructor
@Slf4j
public class BenchmarkDemoController {

    private final BenchmarkService benchmarkService;
    private final PerformanceMetricsService metricsService;


    @GetMapping("/metrics")
    public ResponseEntity<?> getMetrics() {
        return ResponseEntity.ok(metricsService.getAggregatedReport());
    }


    @GetMapping("/metrics/{methodName}")
    public ResponseEntity<?> getMethodMetrics(@PathVariable String methodName) {
        return ResponseEntity.ok(metricsService.getMethodStats(methodName));
    }


    @PostMapping("/metrics/reset")
    public ResponseEntity<?> resetMetrics() {
        metricsService.reset();
        return ResponseEntity.ok(Map.of("status", "reset", "message", "تم إعادة ضبط جميع المقاييس"));
    }


    @GetMapping("/cache-comparison")
    public ResponseEntity<?> benchmarkCache(
            @RequestParam(defaultValue = "1") Long productId,
            @RequestParam(defaultValue = "50") int iterations) {
        return ResponseEntity.ok(benchmarkService.benchmarkProductRead(productId, iterations));
    }


    @GetMapping("/stock-update-comparison")
    public ResponseEntity<?> benchmarkStockUpdate(
            @RequestParam(defaultValue = "1") Long productId,
            @RequestParam(defaultValue = "30") int iterations) {
        return ResponseEntity.ok(benchmarkService.benchmarkStockUpdate(productId, iterations));
    }


    @GetMapping("/full")
    public ResponseEntity<?> runFullBenchmark(
            @RequestParam(defaultValue = "1") Long productId) {
        return ResponseEntity.ok(benchmarkService.runFullBenchmark(productId));
    }
}
