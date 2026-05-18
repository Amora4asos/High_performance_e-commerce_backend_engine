package com.ecommerceengine.ecommerce_engine.scheduler;

import com.ecommerceengine.ecommerce_engine.service.BatchProcessingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * جدولة مهام الدفعات (Batch Scheduler).
 * تُشغل المهام الثقيلة بشكل دوري خارج أوقات الذروة.
 * جزء من NFR4: Batch Processing.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class BatchScheduler {

    private final BatchProcessingService batchProcessingService;

    /**
     * تقرير المبيعات اليومية - كل يوم الساعة 2:00 صباحاً
     */
    @Scheduled(cron = "0 0 2 * * ?")
    public void scheduledDailySalesReport() {
        log.info("[SCHEDULER] تشغيل مهمة تقرير المبيعات اليومية (2:00 AM)");
        batchProcessingService.generateDailySalesReport(100); // Chunk = 100
    }

    /**
     * إعادة شحن المخزون تلقائياً - كل 60 ثانية (للعرض التوضيحي)
     * في الإنتاج يمكن تغييره إلى cron = "0 0 3 * * ?" (3:00 AM)
     */
    @Scheduled(fixedRate = 60000)
    public void scheduledRestockBatch() {
        log.info("[SCHEDULER] تشغيل مهمة إعادة شحن المخزون على دفعات");
        batchProcessingService.restockProductsBatch(50, 10); // Chunk=50, +10 لكل منتج
    }

    /**
     * تنظيف البيانات القديمة - كل أسبوع (يوم الأحد الساعة 4:00 صباحاً)
     */
    @Scheduled(cron = "0 0 4 ? * SUN")
    public void scheduledCleanup() {
        log.info("[SCHEDULER] تشغيل مهمة تنظيف البيانات القديمة (Sunday 4:00 AM)");
        batchProcessingService.cleanupOldData(500, 90); // Chunk=500, >90 days
    }
}
