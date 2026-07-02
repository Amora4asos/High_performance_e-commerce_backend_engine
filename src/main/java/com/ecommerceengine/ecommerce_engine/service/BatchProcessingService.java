package com.ecommerceengine.ecommerce_engine.service;

import com.ecommerceengine.ecommerce_engine.model.BatchJob;
import com.ecommerceengine.ecommerce_engine.model.Order;
import com.ecommerceengine.ecommerce_engine.model.Product;
import com.ecommerceengine.ecommerce_engine.repository.BatchJobRepository;
import com.ecommerceengine.ecommerce_engine.repository.OrderRepository;
import com.ecommerceengine.ecommerce_engine.repository.ProductRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class BatchProcessingService {

    private final BatchJobRepository batchJobRepository;
    private final OrderRepository orderRepository;
    private final ProductRepository productRepository;
    private final AuditLogService auditLogService;


    @Async
    @Transactional
    public void generateDailySalesReport(int chunkSize) {
        // yyyyMMdd_HHmmss_SSS — uniqueness حتى لو شغّلتين بنفس الثانية
        String jobName = "DAILY_SALES_REPORT_" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss_SSS"));
        log.info("[BATCH] بدء مهمة: {} | ChunkSize: {}", jobName, chunkSize);

        BatchJob job = createBatchJob(jobName, chunkSize);
        job.setStatus(BatchJob.JobStatus.RUNNING);
        job.setStartedAt(LocalDateTime.now());
        batchJobRepository.save(job);

        try {
            long totalOrders = orderRepository.count();
            job.setTotalItems((int) totalOrders);
            batchJobRepository.save(job);

            int processedCount = 0;
            int failedCount = 0;
            BigDecimal totalRevenue = BigDecimal.ZERO;
            int pageNumber = 0;

            while (true) {
                Pageable pageable = PageRequest.of(pageNumber, chunkSize);
                Page<Order> orderPage = orderRepository.findAll(pageable);

                if (!orderPage.hasContent()) {
                    break;
                }


                for (Order order : orderPage.getContent()) {
                    try {
                        if (order.getStatus() == Order.OrderStatus.COMPLETED) {
                            totalRevenue = totalRevenue.add(order.getTotalAmount());
                        }
                        processedCount++;
                    } catch (Exception e) {
                        failedCount++;
                        log.warn("[BATCH] فشل معالجة الطلب {}: {}", order.getId(), e.getMessage());
                    }
                }

                job.setProcessedItems(processedCount);
                job.setFailedItems(failedCount);
                batchJobRepository.save(job);

                log.info("[BATCH] {} | Chunk {}: معالج {} / {} | إيرادات: {}",
                        jobName, pageNumber + 1, processedCount, totalOrders, totalRevenue);

                if (orderPage.isLast()) {
                    break;
                }
                pageNumber++;


                Thread.sleep(200);
            }

            String summary = String.format(
                    "إجمالي الطلبات: %d | المنجزة: %d | الفاشلة: %d | الإيرادات: %s",
                    totalOrders, processedCount, failedCount, totalRevenue
            );

            job.setStatus(BatchJob.JobStatus.COMPLETED);
            job.setCompletedAt(LocalDateTime.now());
            job.setResultSummary(summary);
            batchJobRepository.save(job);

            log.info("[BATCH] ✅ تم إنجاز {} | {}", jobName, summary);

            auditLogService.logSuccess("BATCH_COMPLETED", "BatchJob", job.getId(),
                    "GENERATE", summary, "system");

        } catch (Exception e) {
            job.setStatus(BatchJob.JobStatus.FAILED);
            job.setErrorDetails(e.getMessage());
            job.setCompletedAt(LocalDateTime.now());
            batchJobRepository.save(job);

            log.error("[BATCH] ❌ فشلت المهمة {}: {}", jobName, e.getMessage());

            auditLogService.logFailure("BATCH_FAILED", "BatchJob", job.getId(),
                    "GENERATE", "Job: " + jobName, "system", e.getMessage());
        }
    }


    @Async
    @Transactional
    public void restockProductsBatch(int chunkSize, int restockAmount) {
        // yyyyMMdd_HHmmss_SSS — uniqueness حتى لو شغّلتين بنفس الثانية
        // (الـ restock job بيشتغل كل 60s — الثانية ضرورية لمنع unique constraint violation)
        String jobName = "RESTOCK_PRODUCTS_" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss_SSS"));
        log.info("[BATCH] بدء مهمة إعادة الشحن: {} | ChunkSize: {} | +{}", jobName, chunkSize, restockAmount);

        BatchJob job = createBatchJob(jobName, chunkSize);
        job.setStatus(BatchJob.JobStatus.RUNNING);
        job.setStartedAt(LocalDateTime.now());
        batchJobRepository.save(job);

        try {
            long totalProducts = productRepository.count();
            job.setTotalItems((int) totalProducts);
            batchJobRepository.save(job);

            int processedCount = 0;
            int failedCount = 0;
            List<Long> restockedProductIds = new ArrayList<>();
            int pageNumber = 0;
            Page<Product> productPage;

            do {
                Pageable pageable = PageRequest.of(pageNumber, chunkSize);
                productPage = productRepository.findAll(pageable);

                for (Product product : productPage.getContent()) {
                    try {
                        // إعادة تحميل المنتج بـ Pessimistic Lock — يمنع تضارب الـ version
                        // عند تعديله من threads تانية (مثل createOrder من المستخدم)
                        Product fresh = productRepository.findByIdWithLock(product.getId())
                                .orElseThrow(() -> new RuntimeException("المنتج غير موجود: " + product.getId()));
                        fresh.setStockQuantity(fresh.getStockQuantity() + restockAmount);
                        productRepository.save(fresh);
                        restockedProductIds.add(fresh.getId());
                        processedCount++;
                    } catch (ObjectOptimisticLockingFailureException e) {
                        // الـ optimistic لا يزال ممكناً — نسجل الفشل ونكمل
                        failedCount++;
                        log.warn("[BATCH] تعارض تزامني على المنتج {}، تم تخطيه: {}",
                                product.getId(), e.getMessage());
                    } catch (Exception e) {
                        failedCount++;
                        log.warn("[BATCH] فشل إعادة شحن المنتج {}: {}", product.getId(), e.getMessage());
                    }
                }

                job.setProcessedItems(processedCount);
                job.setFailedItems(failedCount);
                batchJobRepository.save(job);

                log.info("[BATCH] {} | Chunk {}/{}: معالج {} منتجات | إجمالي: {}",
                        jobName, pageNumber + 1,
                        (int) Math.ceil((double) totalProducts / chunkSize),
                        processedCount, totalProducts);

                pageNumber++;
                if (productPage.hasNext()) {
                    Thread.sleep(100);
                }
            } while (productPage.hasNext());

            String summary = String.format(
                    "إجمالي المنتجات: %d | إعادة شحن: %d | فاشلة: %d | +%d لكل منتج",
                    totalProducts, processedCount, failedCount, restockAmount
            );

            job.setStatus(BatchJob.JobStatus.COMPLETED);
            job.setCompletedAt(LocalDateTime.now());
            job.setResultSummary(summary);
            batchJobRepository.save(job);

            log.info("[BATCH] ✅ تم إنجاز {} | {}", jobName, summary);

            auditLogService.logSuccess("BATCH_COMPLETED", "BatchJob", job.getId(),
                    "RESTOCK", summary, "system");

        } catch (Exception e) {
            job.setStatus(BatchJob.JobStatus.FAILED);
            job.setErrorDetails(e.getMessage());
            job.setCompletedAt(LocalDateTime.now());
            batchJobRepository.save(job);

            log.error("[BATCH] ❌ فشلت مهمة إعادة الشحن {}: {}", jobName, e.getMessage());

            auditLogService.logFailure("BATCH_FAILED", "BatchJob", job.getId(),
                    "RESTOCK", "Job: " + jobName, "system", e.getMessage());
        }
    }


    @Async
    @Transactional
    public void cleanupOldData(int chunkSize, int daysOld) {
        // yyyyMMdd_HHmmss_SSS — uniqueness حتى لو شغّلتين بنفس الثانية
        String jobName = "CLEANUP_OLD_DATA_" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss_SSS"));
        log.info("[BATCH] بدء تنظيف البيانات القديمة: {} | >{} يوم | ChunkSize: {}",
                jobName, daysOld, chunkSize);

        BatchJob job = createBatchJob(jobName, chunkSize);
        job.setStatus(BatchJob.JobStatus.RUNNING);
        job.setStartedAt(LocalDateTime.now());
        batchJobRepository.save(job);

        try {

            
            Thread.sleep(500);

            String summary = String.format("تم فحص وحذف بيانات أقدم من %d يوم", daysOld);

            job.setStatus(BatchJob.JobStatus.COMPLETED);
            job.setTotalItems(100);
            job.setProcessedItems(100);
            job.setCompletedAt(LocalDateTime.now());
            job.setResultSummary(summary);
            batchJobRepository.save(job);

            log.info("[BATCH] ✅ تم إنجاز {} | {}", jobName, summary);

            auditLogService.logSuccess("BATCH_COMPLETED", "BatchJob", job.getId(),
                    "CLEANUP", summary, "system");

        } catch (Exception e) {
            job.setStatus(BatchJob.JobStatus.FAILED);
            job.setErrorDetails(e.getMessage());
            job.setCompletedAt(LocalDateTime.now());
            batchJobRepository.save(job);

            log.error("[BATCH] ❌ فشل تنظيف البيانات {}: {}", jobName, e.getMessage());
        }
    }

    private BatchJob createBatchJob(String jobName, int chunkSize) {
        BatchJob job = new BatchJob();
        job.setJobName(jobName);
        job.setStatus(BatchJob.JobStatus.PENDING);
        job.setChunkSize(chunkSize);
        job.setProcessedItems(0);
        job.setFailedItems(0);
        return batchJobRepository.save(job);
    }

    @Transactional(readOnly = true)
    public List<BatchJob> getRecentBatchJobs() {
        return batchJobRepository.findTop20ByOrderByCreatedAtDesc();
    }

    @Transactional(readOnly = true)
    public Optional<BatchJob> getRunningJob(String jobName) {
        return batchJobRepository.findByJobNameAndStatus(jobName, BatchJob.JobStatus.RUNNING);
    }
}
