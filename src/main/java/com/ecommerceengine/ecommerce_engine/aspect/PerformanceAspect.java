package com.ecommerceengine.ecommerce_engine.aspect;

import com.ecommerceengine.ecommerce_engine.service.PerformanceMetricsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;

import java.util.regex.Pattern;

/**
 * PerformanceAspect — يقيس زمن تنفيذ كل method في طبقة Service / Controller / Repository.
 *
 * ⚠️ ملاحظة هامة: يجب استثناء PerformanceMetricsService من الـ pointcut،
 * وإلا يحدث infinite recursion:
 *   recordMetric() → PerformanceAspect → recordMetric() → PerformanceAspect → ... → StackOverflowError
 */
@Aspect
@Component
@Slf4j
@RequiredArgsConstructor
public class PerformanceAspect {

    private final PerformanceMetricsService metricsService;

    // Pre-compile patterns مرة واحدة لتحسين الأداء وتفادي issues في الـ compilation
    private static final Pattern DELETE_PATTERN = Pattern.compile(
            "\\b(delete|remove|clear|evict|purge|drop|terminate|cancel|refund)\\b"
    );
    private static final Pattern WRITE_PATTERN = Pattern.compile(
            "\\b(create|save|update|add|insert|deduct|set|register|login|publish|send|process|restock|generate|mark|build|checkout|assign|record)\\b"
    );
    private static final Pattern READ_PATTERN = Pattern.compile(
            "\\b(find|get|list|search|count|exists|is|has|fetch|load|read|check)\\b"
    );

    @Around("execution(* com.ecommerceengine.ecommerce_engine.service..*.*(..)) "
            + "&& !execution(* com.ecommerceengine.ecommerce_engine.service.PerformanceMetricsService.*(..))")
    public Object trackServicePerformance(ProceedingJoinPoint joinPoint) throws Throwable {
        return track(joinPoint, "Service");
    }

    @Around("execution(* com.ecommerceengine.ecommerce_engine.controller..*.*(..))")
    public Object trackControllerPerformance(ProceedingJoinPoint joinPoint) throws Throwable {
        return track(joinPoint, "Controller");
    }

    @Around("execution(* com.ecommerceengine.ecommerce_engine.repository..*.*(..))")
    public Object trackReadPerformance(ProceedingJoinPoint joinPoint) throws Throwable {
        return track(joinPoint, "Repository");
    }

    private Object track(ProceedingJoinPoint joinPoint, String layer) throws Throwable {
        String methodName = joinPoint.getSignature().toShortString();
        String operationType = classifyOperation(methodName);
        long startNs = System.nanoTime();

        try {
            Object result = joinPoint.proceed();
            long durationMs = (System.nanoTime() - startNs) / 1_000_000;
            log.info("[AOP-PERF] {} | {} | النوع: {} | الزمن: {}ms | الحالة: SUCCESS",
                    layer, methodName, operationType, durationMs);
            safeRecordMetric(methodName, operationType, durationMs, true);
            return result;
        } catch (Exception e) {
            long durationMs = (System.nanoTime() - startNs) / 1_000_000;
            log.error("[AOP-PERF] {} | {} | النوع: {} | الزمن: {}ms | الحالة: FAILURE | الخطأ: {}",
                    layer, methodName, operationType, durationMs, e.getMessage());
            safeRecordMetric(methodName, operationType, durationMs, false);
            throw e;
        }
    }

    /**
     * wrapper آمن حول recordMetric — حتى لو فشلت، ما بيسبب recursion أو يأخر الـ main flow.
     */
    private void safeRecordMetric(String methodName, String operationType, long durationMs, boolean success) {
        try {
            metricsService.recordMetric(methodName, operationType, durationMs, success);
        } catch (Exception e) {
            // ignore — الـ metrics مش critical، ما بدنا نعطّل الـ main flow
            log.debug("[AOP-PERF] فشل تسجيل المقياس لـ {}: {}", methodName, e.getMessage());
        }
    }

    private String classifyOperation(String methodName) {
        String lower = methodName.toLowerCase();

        if (DELETE_PATTERN.matcher(lower).find()) {
            return "DELETE";
        }
        if (WRITE_PATTERN.matcher(lower).find()) {
            return "WRITE";
        }
        if (READ_PATTERN.matcher(lower).find()) {
            return "READ";
        }
        return "OTHER";
    }
}
