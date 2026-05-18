package com.ecommerceengine.ecommerce_engine.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.concurrent.TimeUnit;

/**
 * Annotation لتقييد معدل الطلبات (Rate Limiting).
 * يستخدم خوارزمية Token Bucket للتحكم في القدرة.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RateLimited {

    /**
     * الحد الأقصى لعدد الطلبات المسموح بها في النافذة الزمنية
     */
    int capacity() default 10;

    /**
     * عدد التوكنات التي تُعاد تعبئتها في كل فترة
     */
    int refillTokens() default 10;

    /**
     * مدة النافذة الزمنية لإعادة التعبئة
     */
    long refillDuration() default 1;

    /**
     * وحدة الزمن (ثانية، دقيقة، ساعة)
     */
    TimeUnit timeUnit() default TimeUnit.MINUTES;

    /**
     * مفتاح التقييد: إذا كان "user" يتم التقييد حسب المستخدم،
     * وإذا كان "ip" يتم التقييد حسب IP العميل
     */
    String keyType() default "ip";
}
