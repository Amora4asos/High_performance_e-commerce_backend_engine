package com.ecommerceengine.ecommerce_engine.aspect;

import com.ecommerceengine.ecommerce_engine.annotation.CircuitBreakerEnabled;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * AOP Aspect لتطبيق Circuit Breaker Pattern.
 * يحمي النظام من الانهيار المتسلسل (Cascading Failure)
 * عند فشل خدمة خارجية (مثل RabbitMQ أو Payment Gateway).
 *
 * الحالات:
 * - CLOSED: الوضع الطبيعي، جميع الطلبات تمر
 * - OPEN: الدائرة مفتوحة، الطلبات تُرفض فوراً
 * - HALF_OPEN: اختبار إعادة الاتصال بعد فترة recovery
 */
@Aspect
@Component
@Slf4j
public class CircuitBreakerAspect {

    private final ConcurrentHashMap<String, CircuitBreakerState> breakers = new ConcurrentHashMap<>();

    @Around("@annotation(circuitBreaker)")
    public Object applyCircuitBreaker(ProceedingJoinPoint joinPoint, CircuitBreakerEnabled circuitBreaker) throws Throwable {
        String methodName = joinPoint.getSignature().toShortString();
        CircuitBreakerState state = breakers.computeIfAbsent(methodName,
                k -> new CircuitBreakerState(circuitBreaker.failureThreshold(),
                        circuitBreaker.recoveryTimeout(),
                        circuitBreaker.halfOpenMaxCalls()));

        CircuitStatus status = state.getStatus();

        if (status == CircuitStatus.OPEN) {
            log.warn("[CIRCUIT-BREAKER] الدائرة مفتوحة لـ {} | رفض الطلب فوراً", methodName);
            throw new RuntimeException("الخدمة غير متوفرة حالياً (Circuit Breaker OPEN). الرجاء المحاولة لاحقاً.");
        }

        try {
            Object result = joinPoint.proceed();
            state.recordSuccess();
            log.debug("[CIRCUIT-BREAKER] نجاح: {} | الحالة: {}", methodName, state.getStatus());
            return result;
        } catch (Exception e) {
            state.recordFailure();
            log.error("[CIRCUIT-BREAKER] فشل: {} | الحالة: {} | السبب: {}",
                    methodName, state.getStatus(), e.getMessage());
            throw e;
        }
    }

    enum CircuitStatus { CLOSED, OPEN, HALF_OPEN }

    static class CircuitBreakerState {
        private final int failureThreshold;
        private final long recoveryTimeout;
        private final int halfOpenMaxCalls;

        private CircuitStatus status = CircuitStatus.CLOSED;
        private final AtomicInteger failureCount = new AtomicInteger(0);
        private final AtomicInteger halfOpenSuccessCount = new AtomicInteger(0);
        private volatile long lastFailureTime = 0;

        CircuitBreakerState(int failureThreshold, long recoveryTimeout, int halfOpenMaxCalls) {
            this.failureThreshold = failureThreshold;
            this.recoveryTimeout = recoveryTimeout;
            this.halfOpenMaxCalls = halfOpenMaxCalls;
        }

        synchronized CircuitStatus getStatus() {
            if (status == CircuitStatus.OPEN) {
                long elapsed = System.currentTimeMillis() - lastFailureTime;
                if (elapsed >= recoveryTimeout) {
                    status = CircuitStatus.HALF_OPEN;
                    halfOpenSuccessCount.set(0);
                    log.info("[CIRCUIT-BREAKER] انتقال من OPEN إلى HALF_OPEN بعد {}ms", recoveryTimeout);
                }
            }
            return status;
        }

        synchronized void recordSuccess() {
            if (status == CircuitStatus.HALF_OPEN) {
                int successes = halfOpenSuccessCount.incrementAndGet();
                if (successes >= halfOpenMaxCalls) {
                    status = CircuitStatus.CLOSED;
                    failureCount.set(0);
                    log.info("[CIRCUIT-BREAKER] انتقال من HALF_OPEN إلى CLOSED | استعادة الخدمة");
                }
            } else if (status == CircuitStatus.CLOSED) {
                failureCount.set(0);
            }
        }

        synchronized void recordFailure() {
            lastFailureTime = System.currentTimeMillis();

            if (status == CircuitStatus.HALF_OPEN) {
                status = CircuitStatus.OPEN;
                log.warn("[CIRCUIT-BREAKER] انتقال من HALF_OPEN إلى OPEN | فشل الاختبار");
            } else if (status == CircuitStatus.CLOSED) {
                int failures = failureCount.incrementAndGet();
                if (failures >= failureThreshold) {
                    status = CircuitStatus.OPEN;
                    log.error("[CIRCUIT-BREAKER] انتقال من CLOSED إلى OPEN | {} أخطاء متتالية", failures);
                }
            }
        }
    }
}
