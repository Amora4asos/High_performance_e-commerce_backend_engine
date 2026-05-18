package com.ecommerceengine.ecommerce_engine.controller;

import com.ecommerceengine.ecommerce_engine.annotation.RateLimited;
import com.ecommerceengine.ecommerce_engine.health.ResourceHealthIndicator;
import com.ecommerceengine.ecommerce_engine.service.LoadBalancerService;
import com.ecommerceengine.ecommerce_engine.service.ResourceMonitorService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Controller للعرض التوضيحي (Demo) لإدارة الموارد وتوزيع الأحمال.
 */
@RestController
@RequestMapping("/api/resource-demo")
@RequiredArgsConstructor
@Slf4j
public class ResourceDemoController {

    private final ResourceMonitorService resourceMonitorService;
    private final ResourceHealthIndicator resourceHealthIndicator;
    private final LoadBalancerService loadBalancerService;

    /**
     * عرض حالة موارد النظام (CPU, Memory, Threads)
     */
    @GetMapping("/status")
    public ResponseEntity<?> getResourceStatus() {
        Map<String, Object> status = new HashMap<>(resourceHealthIndicator.getHealthDetails());

        java.lang.management.ThreadMXBean threads = java.lang.management.ManagementFactory.getThreadMXBean();
        status.put("threadCount", threads.getThreadCount());
        status.put("peakThreadCount", threads.getPeakThreadCount());

        double load = java.lang.management.ManagementFactory.getOperatingSystemMXBean().getSystemLoadAverage();
        status.put("systemLoad", load < 0 ? "N/A" : String.format("%.2f", load));

        return ResponseEntity.ok(status);
    }

    /**
     * اختبار Rate Limiting - يُسمح بـ 5 طلبات فقط في الدقيقة
     */
    @GetMapping("/rate-limit-test")
    @RateLimited(capacity = 5, refillTokens = 5, refillDuration = 1)
    public ResponseEntity<?> testRateLimit() {
        Map<String, Object> result = new HashMap<>();
        result.put("message", "تم السماح بالطلب ✅");
        result.put("timestamp", java.time.Instant.now().toString());
        result.put("note", "أرسل أكثر من 5 طلبات في الدقيقة لترى الرفض (429)");
        return ResponseEntity.ok(result);
    }

    /**
     * عرض العقد المتاحة في Load Balancer
     */
    @GetMapping("/load-balancer/nodes")
    public ResponseEntity<?> getLoadBalancerNodes() {
        List<String> nodes = loadBalancerService.getAvailableNodes();
        Map<String, Object> result = new HashMap<>();
        result.put("nodes", nodes);
        result.put("strategy", "Round-Robin");
        result.put("totalNodes", nodes.size());
        return ResponseEntity.ok(result);
    }

    /**
     * توزيع مهمة باستخدام Load Balancer
     */
    @GetMapping("/load-balancer/distribute")
    public ResponseEntity<?> distributeTask(
            @RequestParam(defaultValue = "task-1") String taskId) {
        String node = loadBalancerService.distributeTask(taskId);
        Map<String, Object> result = new HashMap<>();
        result.put("taskId", taskId);
        result.put("assignedNode", node);
        result.put("strategy", "Round-Robin");
        return ResponseEntity.ok(result);
    }

    /**
     * توزيع مهام متعدرة باستخدام Weighted Round-Robin
     */
    @GetMapping("/load-balancer/weighted")
    public ResponseEntity<?> distributeWeighted(
            @RequestParam(defaultValue = "heavy-task") String taskId) {
        int[] weights = {3, 2, 1}; // Node-1 أقوى (3x), Node-2 متوسط (2x), Node-3 ضعيف (1x)
        String node = loadBalancerService.distributeWeighted(taskId, weights);
        Map<String, Object> result = new HashMap<>();
        result.put("taskId", taskId);
        result.put("assignedNode", node);
        result.put("strategy", "Weighted Round-Robin");
        result.put("weights", weights);
        return ResponseEntity.ok(result);
    }
}
