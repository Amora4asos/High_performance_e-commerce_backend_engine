package com.ecommerceengine.ecommerce_engine.aspect;

import com.ecommerceengine.ecommerce_engine.annotation.RateLimited;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * AOP Aspect لتطبيق Rate Limiting باستخدام خوارزمية Token Bucket.
 * يحمي الموارد من الاستهلاك المفرط (Overloading).
 */
@Aspect
@Component
@Slf4j
public class RateLimitingAspect {

    private final ConcurrentHashMap<String, TokenBucket> buckets = new ConcurrentHashMap<>();

    @Around("@annotation(rateLimited)")
    public Object applyRateLimit(ProceedingJoinPoint joinPoint, RateLimited rateLimited) throws Throwable {
        String key = generateKey(joinPoint, rateLimited);
        TokenBucket bucket = buckets.computeIfAbsent(key, k -> new TokenBucket(
                rateLimited.capacity(),
                rateLimited.refillTokens(),
                rateLimited.refillDuration(),
                rateLimited.timeUnit()
        ));

        if (!bucket.tryConsume()) {
            log.warn("[RATE-LIMIT] تم تجاوز الحد المسموح به: {} | Key: {}",
                    joinPoint.getSignature().toShortString(), key);
            throw new RuntimeException("تم تجاوز الحد المسموح به من الطلبات (429 Too Many Requests). الرجاء الانتظار والمحاولة لاحقاً.");
        }

        log.debug("[RATE-LIMIT] طلب مسموح به: {} | Key: {} | Tokens متبقية: {}",
                joinPoint.getSignature().toShortString(), key, bucket.getAvailableTokens());

        return joinPoint.proceed();
    }

    private String generateKey(ProceedingJoinPoint joinPoint, RateLimited rateLimited) {
        String methodName = joinPoint.getSignature().toShortString();

        if ("user".equals(rateLimited.keyType())) {
            // في حالة التقييد حسب المستخدم - يمكن استخراجه من SecurityContext
            return methodName + ":user:" + getClientIdentifier();
        }

        // التقييد الافتراضي حسب IP
        return methodName + ":ip:" + getClientIp();
    }

    private String getClientIp() {
        try {
            ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            if (attrs != null) {
                HttpServletRequest request = attrs.getRequest();
                String ip = request.getHeader("X-Forwarded-For");
                if (ip == null || ip.isEmpty()) {
                    ip = request.getRemoteAddr();
                }
                return ip != null ? ip : "unknown";
            }
        } catch (Exception e) {
            log.debug("[RATE-LIMIT] تعذر الحصول على IP: {}", e.getMessage());
        }
        return "unknown";
    }

    private String getClientIdentifier() {
        // يمكن استبداله باستخراج اسم المستخدم من JWT/SecurityContext
        return getClientIp();
    }

    /**
     * Token Bucket لتخزين الحالة
     */
    static class TokenBucket {
        private final int capacity;
        private final int refillTokens;
        private final long refillDurationNanos;
        private double availableTokens;
        private long lastRefillTimestamp;

        TokenBucket(int capacity, int refillTokens, long refillDuration, TimeUnit timeUnit) {
            this.capacity = capacity;
            this.refillTokens = refillTokens;
            this.refillDurationNanos = timeUnit.toNanos(refillDuration);
            this.availableTokens = capacity;
            this.lastRefillTimestamp = System.nanoTime();
        }

        synchronized boolean tryConsume() {
            refill();
            if (availableTokens >= 1) {
                availableTokens--;
                return true;
            }
            return false;
        }

        synchronized double getAvailableTokens() {
            refill();
            return availableTokens;
        }

        private void refill() {
            long now = System.nanoTime();
            long elapsed = now - lastRefillTimestamp;

            if (elapsed > refillDurationNanos && refillDurationNanos > 0) {
                long periods = elapsed / refillDurationNanos;
                double tokensToAdd = periods * refillTokens;
                availableTokens = Math.min(capacity, availableTokens + tokensToAdd);
                lastRefillTimestamp = now;
            }
        }
    }
}
