package com.ecommerceengine.ecommerce_engine.health;

import com.ecommerceengine.ecommerce_engine.service.ResourceMonitorService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.lang.management.MemoryUsage;
import java.util.HashMap;
import java.util.Map;

/**
 * خدمة فحص صحة الموارد (Resource Health Check).
 * تُستخدم من قبل ResourceDemoController لتوفير معلومات الصحة.
 * يمكن ربطها لاحقاً بـ Actuator عند توفر المكتبة.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ResourceHealthIndicator {

    private final ResourceMonitorService resourceMonitorService;

    public Map<String, Object> getHealthDetails() {
        MemoryMXBean memoryMXBean = ManagementFactory.getMemoryMXBean();
        MemoryUsage heap = memoryMXBean.getHeapMemoryUsage();

        long heapUsedMB = heap.getUsed() / (1024 * 1024);
        long heapMaxMB = heap.getMax() / (1024 * 1024);
        double heapUsagePercent = heapMaxMB > 0 ? ((double) heapUsedMB / heapMaxMB) * 100 : 0;

        boolean underStress = resourceMonitorService.isSystemUnderStress();

        Map<String, Object> details = new HashMap<>();
        details.put("heapUsageMB", heapUsedMB);
        details.put("heapMaxMB", heapMaxMB);
        details.put("heapUsagePercent", String.format("%.1f%%", heapUsagePercent));
        details.put("underStress", underStress);
        details.put("status", underStress ? "OVERLOADED" : "HEALTHY");

        if (underStress) {
            details.put("recommendation", "Consider scaling horizontally or reducing load");
            log.warn("[HEALTH] حالة النظام: OVERLOADED | Heap: {}%", String.format("%.1f", heapUsagePercent));
        } else {
            log.debug("[HEALTH] حالة النظام: HEALTHY | Heap: {}%", String.format("%.1f", heapUsagePercent));
        }

        return details;
    }
}
