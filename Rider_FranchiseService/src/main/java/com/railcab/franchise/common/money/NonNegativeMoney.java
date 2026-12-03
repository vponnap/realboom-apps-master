package com.railcab.franchise.common.money;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.math.BigDecimal;

/**
 * A {@link Money} of zero or more with at most {@value #MAX_INTEGER_DIGITS} digits before the decimal point (what the amount columns
 * hold); null is valid (combine with {@code @NotNull} when required). The decimals are already held to the currency when the
 * amount is read.
 */
@Documented
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = NonNegativeMoney.Validator.class)
public @interface NonNegativeMoney {

    /** Digits allowed before the decimal point. */
    int MAX_INTEGER_DIGITS = 12;

    /** @return the message when the amount is negative or too large */
    String message() default "must be an amount of zero or more with at most 12 digits before the decimal point";

    /** @return validation groups */
    Class<?>[] groups() default {};

    /** @return payload */
    Class<? extends Payload>[] payload() default {};

    /** Checks the value of the amount. */
    class Validator implements ConstraintValidator<NonNegativeMoney, Money> {
        @Override
        public boolean isValid(Money money, ConstraintValidatorContext context) {
            if (money == null) {
                return true;
            }
            BigDecimal value = money.value();
            return value.signum() >= 0 && value.precision() - value.scale() <= MAX_INTEGER_DIGITS;
        }
    }
}
