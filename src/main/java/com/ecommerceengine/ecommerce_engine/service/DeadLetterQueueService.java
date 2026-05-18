package com.ecommerceengine.ecommerce_engine.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

/**
 * خدمة معالجة الرسائل الفاشلة (Dead Letter Queue - DLQ).
 * تستقبل الرسائل التي فشلت في المعالجة بعد عدة محاولات،
 * وتسجلها للمراجعة اليدوية لاحقاً.
 * جزء من NFR3: Asynchronous Queues - ضمان عدم فقدان البيانات.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class DeadLetterQueueService {

    private final AuditLogService auditLogService;

    /**
     * Listener على Dead Letter Queue.
     * يتم إرسال الرسائل الفاشلة هنا تلقائياً عند تجاوز عدد المحاولات.
     */
    @RabbitListener(queues = "order.dlq")
    @Async
    public void handleDeadLetter(String failedMessage) {
        log.error("[DLQ] تم استلام رسالة فاشلة: {}", failedMessage);

        auditLogService.logFailure("DLQ_MESSAGE", "RabbitMQ", null,
                "PROCESS", "Message moved to DLQ: " + failedMessage,
                "system", "Message failed after max retry attempts");

        // هنا يمكن:
        // 1. إرسال إشعار للمسؤول
        // 2. تخزين الرسالة في جدول dead_letters
        // 3. إعادة المحاولة اليدوية
        // 4. تحليل سبب الفشل
    }

    /**
     * إعادة محاولة معالجة رسالة فاشلة (Manual Retry).
     */
    public void retryFailedMessage(String message) {
        log.info("[DLQ] محاولة إعادة معالجة الرسالة: {}", message);
        // منطق إعادة الإرسال إلى Queue الأصلي
    }
}
