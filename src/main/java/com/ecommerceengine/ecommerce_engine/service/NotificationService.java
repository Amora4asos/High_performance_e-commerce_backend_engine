package com.ecommerceengine.ecommerce_engine.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

/**
 * خدمة الإشعارات (Notification Service).
 * تُستخدم لإرسال إشعارات خارج المسار الرئيسي.
 * لم تعد تستمع مباشرة على RabbitMQ (يتم ذلك عبر AsyncInvoiceService).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class NotificationService {

    @Async
    public void sendEmailNotification(String recipient, String subject, String body) {
        log.info("[NOTIFICATION] إرسال بريد إلكتروني إلى: {} | الموضوع: {}", recipient, subject);
        // محاكاة إرسال بريد إلكتروني
        try {
            Thread.sleep(300);
            log.info("[NOTIFICATION] تم إرسال البريد الإلكتروني بنجاح إلى {}", recipient);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.error("[NOTIFICATION] فشل إرسال البريد الإلكتروني");
        }
    }

    @Async
    public void sendSmsNotification(String phoneNumber, String message) {
        log.info("[NOTIFICATION] إرسال SMS إلى: {}", phoneNumber);
        try {
            Thread.sleep(200);
            log.info("[NOTIFICATION] تم إرسال SMS بنجاح");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
