package com.ecommerceengine.ecommerce_engine.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * كيان الفاتورة (Invoice) - يُنشأ بشكل غير متزامن (Async)
 * عبر RabbitMQ بعد إتمام الطلب، خارج المسار الرئيسي.
 */
@Entity
@Table(name = "invoices")
@Data
@EqualsAndHashCode(callSuper = true)
@NoArgsConstructor
@AllArgsConstructor
public class Invoice extends BaseEntity {

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "order_id", nullable = false, unique = true)
    private Order order;

    @Column(nullable = false, unique = true)
    private String invoiceNumber; // رقم فريد للفاتورة مثل INV-20260509-001

    @Column(nullable = false)
    private BigDecimal totalAmount;

    @Column(nullable = false)
    private BigDecimal taxAmount; // قيمة الضريبة

    @Column(nullable = false)
    private BigDecimal finalAmount; // المبلغ النهائي بعد الضريبة

    @Enumerated(EnumType.STRING)
    private InvoiceStatus status;

    private String paymentMethod; // طريقة الدفع

    private LocalDateTime issuedAt;

    @Lob
    @Column(columnDefinition = "TEXT")
    private String invoiceContent; // محتوى الفاتورة كـ JSON/XML

    public enum InvoiceStatus {
        PENDING,    // قيد الإنشاء
        GENERATED,  // تم إنشاؤها
        SENT,       // تم إرسالها
        FAILED      // فشل الإنشاء
    }
}
