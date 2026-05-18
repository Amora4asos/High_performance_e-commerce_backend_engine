package com.ecommerceengine.ecommerce_engine.aspect;

import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;

@Aspect
@Component
@Slf4j
public class PerformanceAspect {

    @Around("execution(* com.ecommerceengine.ecommerce_engine.service.*.*(..))")
    public Object trackServicePerformance(ProceedingJoinPoint joinPoint) throws Throwable {
        String methodName = joinPoint.getSignature().toShortString();
        long startTime = System.currentTimeMillis();

        try {
            Object result = joinPoint.proceed();
            long duration = System.currentTimeMillis() - startTime;
            log.info("[AOP-PERFORMANCE] الطريقة: {} | النوع: WRITE | الزمن: {}ms | الحالة: SUCCESS", methodName, duration);
            return result;
        } catch (Exception e) {
            long duration = System.currentTimeMillis() - startTime;
            log.error("[AOP-PERFORMANCE] الطريقة: {} | النوع: WRITE | الزمن: {}ms | الحالة: FAILURE | الخطأ: {}",
                    methodName, duration, e.getMessage());
            throw e;
        }
    }

    @Around("execution(* com.ecommerceengine.ecommerce_engine.controller.*.*(..))")
    public Object trackControllerPerformance(ProceedingJoinPoint joinPoint) throws Throwable {
        String methodName = joinPoint.getSignature().toShortString();
        long startTime = System.currentTimeMillis();

        try {
            Object result = joinPoint.proceed();
            long duration = System.currentTimeMillis() - startTime;
            log.info("[AOP-PERFORMANCE] الـEndpoint: {} | الزمن الإجمالي: {}ms | الحالة: SUCCESS", methodName, duration);
            return result;
        } catch (Exception e) {
            long duration = System.currentTimeMillis() - startTime;
            log.error("[AOP-PERFORMANCE] الـEndpoint: {} | الزمن الإجمالي: {}ms | الحالة: FAILURE | الخطأ: {}",
                    methodName, duration, e.getMessage());
            throw e;
        }
    }

    @Around("execution(* com.ecommerceengine.ecommerce_engine.repository.*.find*(..))")
    public Object trackReadPerformance(ProceedingJoinPoint joinPoint) throws Throwable {
        String methodName = joinPoint.getSignature().toShortString();
        long startTime = System.currentTimeMillis();

        Object result = joinPoint.proceed();
        long duration = System.currentTimeMillis() - startTime;
        log.info("[AOP-PERFORMANCE] القراءة: {} | النوع: READ | الزمن: {}ms", methodName, duration);
        return result;
    }
}
