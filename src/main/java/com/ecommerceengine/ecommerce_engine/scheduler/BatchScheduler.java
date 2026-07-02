package com.ecommerceengine.ecommerce_engine.scheduler;

import com.ecommerceengine.ecommerce_engine.service.BatchProcessingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class BatchScheduler {

    private final BatchProcessingService batchProcessingService;


    @Scheduled(cron = "0 0 2 * * ?")
    public void scheduledDailySalesReport() {
        log.info("[SCHEDULER] تشغيل مهمة تقرير المبيعات اليومية (2:00 AM)");
        batchProcessingService.generateDailySalesReport(100); 
    }


    @Scheduled(fixedRate = 60000)
    public void scheduledRestockBatch() {
        log.info("[SCHEDULER] تشغيل مهمة إعادة شحن المخزون على دفعات");
        batchProcessingService.restockProductsBatch(50, 10); 
    }


    @Scheduled(cron = "0 0 4 ? * SUN")
    public void scheduledCleanup() {
        log.info("[SCHEDULER] تشغيل مهمة تنظيف البيانات القديمة (Sunday 4:00 AM)");
        batchProcessingService.cleanupOldData(500, 90); 
    }
}
