package com.ecommerceengine.ecommerce_engine.controller;

import com.ecommerceengine.ecommerce_engine.model.AuditLog;
import com.ecommerceengine.ecommerce_engine.model.Invoice;
import com.ecommerceengine.ecommerce_engine.service.AsyncInvoiceService;
import com.ecommerceengine.ecommerce_engine.service.AuditLogService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Controller للعرض التوضيحي (Demo) للمعالجة غير المتزامنة (NFR3).
 */
@RestController
@RequestMapping("/api/async-demo")
@RequiredArgsConstructor
@Slf4j
public class AsyncDemoController {

    private final AsyncInvoiceService asyncInvoiceService;
    private final AuditLogService auditLogService;

    /**
     * عرض الفاتورة لطلب معين
     */
    @GetMapping("/invoices/order/{orderId}")
    public ResponseEntity<?> getInvoiceByOrder(@PathVariable Long orderId) {
        Optional<Invoice> invoice = asyncInvoiceService.getInvoiceByOrderId(orderId);
        if (invoice.isPresent()) {
            Map<String, Object> result = new HashMap<>();
            result.put("invoiceNumber", invoice.get().getInvoiceNumber());
            result.put("totalAmount", invoice.get().getTotalAmount());
            result.put("taxAmount", invoice.get().getTaxAmount());
            result.put("finalAmount", invoice.get().getFinalAmount());
            result.put("status", invoice.get().getStatus());
            result.put("issuedAt", invoice.get().getIssuedAt());
            result.put("paymentMethod", invoice.get().getPaymentMethod());
            result.put("content", invoice.get().getInvoiceContent());
            return ResponseEntity.ok(result);
        }
        return ResponseEntity.ok(Map.of("message", "الفاتورة غير موجودة بعد - قد تكون قيد الإنشاء غير المتزامن"));
    }

    /**
     * عرض آخر سجلات التدقيق (Audit Logs)
     */
    @GetMapping("/audit-logs")
    public ResponseEntity<?> getAuditLogs() {
        List<AuditLog> logs = auditLogService.getRecentLogs();
        return ResponseEntity.ok(logs);
    }

    /**
     * عرض سجلات حدث معين
     */
    @GetMapping("/audit-logs/{eventType}")
    public ResponseEntity<?> getAuditLogsByEvent(@PathVariable String eventType) {
        List<AuditLog> logs = auditLogService.getLogsByEventType(eventType);
        return ResponseEntity.ok(logs);
    }

    /**
     * عرض ملخص حالة النظام غير المتزامن
     */
    @GetMapping("/status")
    public ResponseEntity<?> getAsyncStatus() {
        Map<String, Object> status = new HashMap<>();
        status.put("rabbitMQ", "Active");
        status.put("asyncThreadPool", "Running");
        status.put("description", "المعالجة غير المتزامنة تعمل عبر RabbitMQ + @Async Threads");
        status.put("queues", List.of("order.queue", "order.dlq"));
        status.put("listeners", List.of(
                "AsyncInvoiceService.processOrderEvent()",
                "DeadLetterQueueService.handleDeadLetter()"
        ));
        return ResponseEntity.ok(status);
    }
}
