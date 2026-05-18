package com.ecommerceengine.ecommerce_engine.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * سجل التدقيق (Audit Log) - يُسجل جميع الأحداث المهمة في النظام
 * لتتبع ما حدث ومتى ومن قبل من.
 * يُستخدم في NFR3 لتتبع الأحداث غير المتزامنة.
 */
@Entity
@Table(name = "audit_logs")
@Data
@EqualsAndHashCode(callSuper = true)
@NoArgsConstructor
@AllArgsConstructor
public class AuditLog extends BaseEntity {

    @Column(nullable = false)
    private String eventType; // نوع الحدث: ORDER_CREATED, INVOICE_GENERATED, PAYMENT_PROCESSED, etc.

    @Column(nullable = false)
    private String entityType; // نوع الكيان: Order, Invoice, User, Product

    private Long entityId; // ID للكيان المتأثر

    @Column(nullable = false)
    private String action; // الإجراء: CREATE, UPDATE, DELETE, SEND

    @Lob
    @Column(columnDefinition = "TEXT")
    private String details; // تفاصيل إضافية JSON

    private String performedBy; // من قام بالإجراء (userId أو system)

    private String ipAddress; // IP العميل

    @Enumerated(EnumType.STRING)
    private LogStatus status;

    private String errorMessage; // رسالة الخطأ إذا فشل

    public enum LogStatus {
        SUCCESS,
        FAILURE,
        PENDING
    }
}
