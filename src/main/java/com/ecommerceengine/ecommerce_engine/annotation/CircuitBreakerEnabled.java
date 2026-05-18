package com.ecommerceengine.ecommerce_engine.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Annotation لتفعيل Circuit Breaker على طريقة معينة.
 * يحمي النظام من الانهيار المتسلسل (Cascading Failure)
 * عند فشل خدمة خارجية متكرراً.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface CircuitBreakerEnabled {

    /**
     * عدد الأخطاء المتتالية التي تؤدي إلى فتح الدائرة (OPEN)
     */
    int failureThreshold() default 5;

    /**
     * مدة الانتظار (بالملي ثانية) قبل الانتقال من OPEN إلى HALF_OPEN
     */
    long recoveryTimeout() default 30000;

    /**
     * عدد الطلبات الاختبارية في حالة HALF_OPEN
     */
    int halfOpenMaxCalls() default 3;
}
