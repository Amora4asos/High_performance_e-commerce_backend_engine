package com.ecommerceengine.ecommerce_engine.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface CircuitBreakerEnabled {


    int failureThreshold() default 5;


    long recoveryTimeout() default 30000;


    int halfOpenMaxCalls() default 3;
}
