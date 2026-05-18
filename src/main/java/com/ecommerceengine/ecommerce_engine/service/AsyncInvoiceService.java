package com.ecommerceengine.ecommerce_engine.service;

import com.ecommerceengine.ecommerce_engine.model.Invoice;
import com.ecommerceengine.ecommerce_engine.model.Order;
import com.ecommerceengine.ecommerce_engine.model.OrderItem;
import com.ecommerceengine.ecommerce_engine.repository.InvoiceRepository;
import com.ecommerceengine.ecommerce_engine.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Optional;

/**
 * خدمة الفواتير غير المتزامنة (Async Invoice Service).
 * يُنشأ الفاتورة خارج المسار الرئيسي للطلب عبر RabbitMQ Listener.
 * جزء أساسي من NFR3: Asynchronous Queues.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AsyncInvoiceService {

    private final InvoiceRepository invoiceRepository;
    private final OrderRepository orderRepository;
    private final AuditLogService auditLogService;

    private static final BigDecimal TAX_RATE = new BigDecimal("0.15"); // 15% ضريبة

    /**
     * Listener على RabbitMQ Queue لإنشاء الفاتورة بشكل غير متزامن.
     * هذا الـListener يعمل في Thread منفصل تماماً عن Thread الطلب الأصلي.
     */
    @RabbitListener(queues = "order.queue")
    @Async
    @Transactional
    public void processOrderEvent(String orderIdStr) {
        log.info("[ASYNC-INVOICE] بدء معالجة حدث الطلب {} في Thread: {}",
                orderIdStr, Thread.currentThread().getName());

        try {
            Long orderId = Long.parseLong(orderIdStr);
            Optional<Order> orderOpt = orderRepository.findById(orderId);

            if (orderOpt.isEmpty()) {
                log.warn("[ASYNC-INVOICE] الطلب {} غير موجود", orderId);
                auditLogService.logFailure("INVOICE_GENERATION", "Invoice", null,
                        "CREATE", "Order not found: " + orderId, "system",
                        "Order not found in database");
                return;
            }

            Order order = orderOpt.get();

            // التحقق إذا كانت الفاتورة موجودة مسبقاً
            Optional<Invoice> existingInvoice = invoiceRepository.findByOrderId(orderId);
            if (existingInvoice.isPresent()) {
                log.info("[ASYNC-INVOICE] الفاتورة موجودة مسبقاً للطلب {}", orderId);
                return;
            }

            // محاكاة عملية إنشاء الفاتورة (تستغرق وقت)
            Thread.sleep(500);

            Invoice invoice = generateInvoice(order);
            Invoice savedInvoice = invoiceRepository.save(invoice);

            log.info("[ASYNC-INVOICE] تم إنشاء الفاتورة {} للطلب {} | المبلغ: {}",
                    savedInvoice.getInvoiceNumber(), orderId, invoice.getFinalAmount());

            auditLogService.logSuccess("INVOICE_GENERATED", "Invoice", savedInvoice.getId(),
                    "CREATE", "Invoice " + savedInvoice.getInvoiceNumber() + " for Order " + orderId,
                    "system");

            // محاكاة إرسال إشعار البريد الإلكتروني
            Thread.sleep(300);
            log.info("[ASYNC-INVOICE] تم إرسال إشعار البريد الإلكتروني للفاتورة {}", savedInvoice.getInvoiceNumber());

            auditLogService.logSuccess("EMAIL_SENT", "Invoice", savedInvoice.getId(),
                    "SEND", "Email notification sent for invoice " + savedInvoice.getInvoiceNumber(),
                    "system");

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.error("[ASYNC-INVOICE] تم مقاطعة معالجة الطلب {}", orderIdStr);
        } catch (Exception e) {
            log.error("[ASYNC-INVOICE] فشل إنشاء الفاتورة للطلب {}: {}", orderIdStr, e.getMessage());
            auditLogService.logFailure("INVOICE_GENERATION", "Invoice", null,
                    "CREATE", "Failed for order: " + orderIdStr, "system", e.getMessage());
        }
    }

    private Invoice generateInvoice(Order order) {
        BigDecimal subTotal = order.getTotalAmount();
        BigDecimal taxAmount = subTotal.multiply(TAX_RATE).setScale(2, RoundingMode.HALF_UP);
        BigDecimal finalAmount = subTotal.add(taxAmount).setScale(2, RoundingMode.HALF_UP);

        String invoiceNumber = generateInvoiceNumber(order.getId());

        // بناء محتوى الفاتورة
        StringBuilder content = new StringBuilder();
        content.append("=== فاتورة ضريبية ===\n");
        content.append("رقم الفاتورة: ").append(invoiceNumber).append("\n");
        content.append("رقم الطلب: ").append(order.getId()).append("\n");
        content.append("العميل: ").append(order.getUser().getUsername()).append("\n");
        content.append("تاريخ الإصدار: ").append(LocalDateTime.now()).append("\n\n");
        content.append("--- تفاصيل المنتجات ---\n");
        for (OrderItem item : order.getItems()) {
            content.append(item.getProduct().getName())
                    .append(" x ").append(item.getQuantity())
                    .append(" = ").append(item.getPriceAtPurchase().multiply(BigDecimal.valueOf(item.getQuantity())))
                    .append("\n");
        }
        content.append("\n--- الملخص ---\n");
        content.append("المجموع الفرعي: ").append(subTotal).append("\n");
        content.append("الضريبة (15%): ").append(taxAmount).append("\n");
        content.append("المبلغ النهائي: ").append(finalAmount).append("\n");

        Invoice invoice = new Invoice();
        invoice.setOrder(order);
        invoice.setInvoiceNumber(invoiceNumber);
        invoice.setTotalAmount(subTotal);
        invoice.setTaxAmount(taxAmount);
        invoice.setFinalAmount(finalAmount);
        invoice.setStatus(Invoice.InvoiceStatus.GENERATED);
        invoice.setPaymentMethod("BALANCE_DEDUCT"); // طريقة الدفع: خصم من الرصيد
        invoice.setIssuedAt(LocalDateTime.now());
        invoice.setInvoiceContent(content.toString());

        return invoice;
    }

    private String generateInvoiceNumber(Long orderId) {
        String dateStr = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        return "INV-" + dateStr + "-" + String.format("%04d", orderId);
    }

    @Transactional(readOnly = true)
    public Optional<Invoice> getInvoiceByOrderId(Long orderId) {
        return invoiceRepository.findByOrderId(orderId);
    }

    @Transactional(readOnly = true)
    public Optional<Invoice> getInvoiceByNumber(String invoiceNumber) {
        return invoiceRepository.findByInvoiceNumber(invoiceNumber);
    }
}
