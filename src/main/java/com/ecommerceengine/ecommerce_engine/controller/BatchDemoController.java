package com.ecommerceengine.ecommerce_engine.controller;

import com.ecommerceengine.ecommerce_engine.model.BatchJob;
import com.ecommerceengine.ecommerce_engine.service.BatchProcessingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Controller للعرض التوضيحي (Demo) لمعالجة البيانات على دفعات (NFR4).
 */
@RestController
@RequestMapping("/api/batch-demo")
@RequiredArgsConstructor
@Slf4j
public class BatchDemoController {

    private final BatchProcessingService batchProcessingService;

    /**
     * تشغيل تقرير المبيعات اليومية (Manual Trigger)
     */
    @PostMapping("/sales-report")
    public ResponseEntity<?> runSalesReport(
            @RequestParam(defaultValue = "100") int chunkSize) {
        batchProcessingService.generateDailySalesReport(chunkSize);
        Map<String, Object> result = new HashMap<>();
        result.put("message", "تم بدء مهمة تقرير المبيعات بشكل غير متزامن");
        result.put("chunkSize", chunkSize);
        result.put("status", "RUNNING");
        result.put("note", "تحقق من /api/batch-demo/jobs لمتابعة التقدم");
        return ResponseEntity.ok(result);
    }

    /**
     * تشغيل إعادة شحن المخزون على دفعات (Manual Trigger)
     */
    @PostMapping("/restock")
    public ResponseEntity<?> runRestockBatch(
            @RequestParam(defaultValue = "50") int chunkSize,
            @RequestParam(defaultValue = "10") int amount) {
        batchProcessingService.restockProductsBatch(chunkSize, amount);
        Map<String, Object> result = new HashMap<>();
        result.put("message", "تم بدء مهمة إعادة شحن المخزون بشكل غير متزامن");
        result.put("chunkSize", chunkSize);
        result.put("restockAmount", amount);
        result.put("status", "RUNNING");
        return ResponseEntity.ok(result);
    }

    /**
     * تشغيل تنظيف البيانات القديمة (Manual Trigger)
     */
    @PostMapping("/cleanup")
    public ResponseEntity<?> runCleanup(
            @RequestParam(defaultValue = "500") int chunkSize,
            @RequestParam(defaultValue = "90") int daysOld) {
        batchProcessingService.cleanupOldData(chunkSize, daysOld);
        Map<String, Object> result = new HashMap<>();
        result.put("message", "تم بدء مهمة تنظيف البيانات القديمة");
        result.put("daysOld", daysOld);
        result.put("status", "RUNNING");
        return ResponseEntity.ok(result);
    }

    /**
     * عرض آخر المهام المنفذة
     */
    @GetMapping("/jobs")
    public ResponseEntity<?> getBatchJobs() {
        List<BatchJob> jobs = batchProcessingService.getRecentBatchJobs();
        return ResponseEntity.ok(jobs);
    }

    /**
     * عرض حالة مهمة دفعات بالتفصيل
     */
    @GetMapping("/jobs/{jobName}")
    public ResponseEntity<?> getBatchJobStatus(@PathVariable String jobName) {
        var jobOpt = batchProcessingService.getRunningJob(jobName);
        if (jobOpt.isPresent()) {
            BatchJob job = jobOpt.get();
            Map<String, Object> status = new HashMap<>();
            status.put("jobName", job.getJobName());
            status.put("status", job.getStatus());
            status.put("progressPercent", job.getProgressPercent());
            status.put("processedItems", job.getProcessedItems());
            status.put("totalItems", job.getTotalItems());
            status.put("failedItems", job.getFailedItems());
            status.put("chunkSize", job.getChunkSize());
            status.put("startedAt", job.getStartedAt());
            status.put("completedAt", job.getCompletedAt());
            return ResponseEntity.ok(status);
        }
        return ResponseEntity.ok(Map.of("message", "لا توجد مهمة قيد التشغيل بهذا الاسم"));
    }

    /**
     * عرض ملخص حالة الدفعات
     */
    @GetMapping("/status")
    public ResponseEntity<?> getBatchStatus() {
        List<BatchJob> jobs = batchProcessingService.getRecentBatchJobs();

        long completed = jobs.stream().filter(j -> j.getStatus() == BatchJob.JobStatus.COMPLETED).count();
        long failed = jobs.stream().filter(j -> j.getStatus() == BatchJob.JobStatus.FAILED).count();
        long running = jobs.stream().filter(j -> j.getStatus() == BatchJob.JobStatus.RUNNING).count();

        Map<String, Object> status = new HashMap<>();
        status.put("totalJobs", jobs.size());
        status.put("completed", completed);
        status.put("failed", failed);
        status.put("running", running);
        status.put("chunkProcessing", "Active");
        status.put("scheduledJobs", List.of(
                "Daily Sales Report (2:00 AM)",
                "Restock Products (every 60s)",
                "Cleanup Old Data (Sunday 4:00 AM)"
        ));

        return ResponseEntity.ok(status);
    }
}
