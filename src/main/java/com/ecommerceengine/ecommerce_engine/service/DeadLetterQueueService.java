package com.ecommerceengine.ecommerce_engine.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class DeadLetterQueueService {

    private final AuditLogService auditLogService;


    @RabbitListener(queues = "order.dlq")
    @Async
    public void handleDeadLetter(String failedMessage) {
        log.error("[DLQ] تم استلام رسالة فاشلة: {}", failedMessage);

        auditLogService.logFailure("DLQ_MESSAGE", "RabbitMQ", null,
                "PROCESS", "Message moved to DLQ: " + failedMessage,
                "system", "Message failed after max retry attempts");


        

        

    }


    public void retryFailedMessage(String message) {
        log.info("[DLQ] محاولة إعادة معالجة الرسالة: {}", message);

    }
}
