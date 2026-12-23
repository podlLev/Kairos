package com.kairos.common.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** The annotated value must be a known IANA time zone id, e.g. {@code Europe/Kyiv}. Null is valid. */
@Documented
@Constraint(validatedBy = TimeZoneValidator.class)
@Target({ElementType.METHOD, ElementType.FIELD, ElementType.ANNOTATION_TYPE, ElementType.CONSTRUCTOR,
        ElementType.PARAMETER, ElementType.TYPE_USE})
@Retention(RetentionPolicy.RUNTIME)
public @interface ValidTimeZone {

    String message() default "Unknown time zone";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
