package com.railway.infrastructure.concurrency;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Classifies every mutable or shared field as one of:
 * {@link StateCategory#IMMUTABLE}, {@link StateCategory#THREAD_CONFINED}, or
 * {@link StateCategory#GUARDED_BY_LOCK}, eliminating unclassified shared mutable state.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface MutableStateClassification {

    StateCategory value();

    String guard() default "N/A";

    enum StateCategory {
        IMMUTABLE,
        THREAD_CONFINED,
        GUARDED_BY_LOCK
    }
}
