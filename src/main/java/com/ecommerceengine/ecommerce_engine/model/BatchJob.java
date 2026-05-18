package com.ecommerceengine.ecommerce_engine.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * كيان مهمة الدفعات (Batch Job) - يتتبع حالة معالجة البيانات على دفعات.
 * يُستخدم في NFR4 لتتبع تقدم المهام الثقيلة.
 */
@Entity
@Table(name = "batch_jobs")
@Data
@EqualsAndHashCode(callSuper = true)
@NoArgsConstructor
@AllArgsConstructor
public class BatchJob extends BaseEntity {

    @Column(nullable = false, unique = true)
    private String jobName; // اسم المهمة: DAILY_SALES_REPORT, RESTOCK_PRODUCTS, CLEANUP_OLD_DATA

    @Enumerated(EnumType.STRING)
    private JobStatus status;

    private Integer totalItems; // إجمالي العناصر المراد معالجتها

    private Integer processedItems; // عدد العناصر التي تم معالجتها

    private Integer failedItems; // عدد العناصر الفاشلة

    private Integer chunkSize; // حجم الدفعة (Chunk)

    private LocalDateTime startedAt;

    private LocalDateTime completedAt;

    @Lob
    @Column(columnDefinition = "TEXT")
    private String resultSummary; // ملخص النتائج

    @Lob
    @Column(columnDefinition = "TEXT")
    private String errorDetails; // تفاصيل الأخطاء

    public enum JobStatus {
        PENDING,    // في الانتظار
        RUNNING,    // قيد التنفيذ
        COMPLETED,  // تم بنجاح
        FAILED,     // فشلت
        CANCELLED   // تم إلغاؤها
    }

    /**
     * نسبة الإنجاز (0-100)
     */
    public int getProgressPercent() {
        if (totalItems == null || totalItems == 0) return 0;
        int processed = processedItems != null ? processedItems : 0;
        return (processed * 100) / totalItems;
    }
}
