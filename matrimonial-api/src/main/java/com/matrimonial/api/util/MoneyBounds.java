package com.matrimonial.api.util;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Bounds of a request {@link Money} amount (money stage 3: {@code @DecimalMin}/{@code @DecimalMax} do not apply to the
 * {@code {code, value}} object). A null amount is valid; combine with {@code @NotNull} when the amount is required.
 */
@Documented
@Constraint(validatedBy = MoneyBoundsValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
public @interface MoneyBounds {

    String message() default "{validation.money.outOfBounds}";

    /** Smallest allowed value (inclusive), as decimal text; empty for none. */
    String min() default "";

    /** Largest allowed value (inclusive), as decimal text; empty for none. */
    String max() default "";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
