package com.matrimonial.api.util;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.math.BigDecimal;

/** Checks a {@link Money} value against its {@link MoneyBounds}; a null amount is valid. */
public class MoneyBoundsValidator implements ConstraintValidator<MoneyBounds, Money> {

    private BigDecimal min;
    private BigDecimal max;

    @Override
    public void initialize(MoneyBounds bounds) {
        min = bounds.min().isBlank() ? null : new BigDecimal(bounds.min());
        max = bounds.max().isBlank() ? null : new BigDecimal(bounds.max());
    }

    @Override
    public boolean isValid(Money money, ConstraintValidatorContext context) {
        if (money == null || money.value() == null) {
            return true;
        }
        return (min == null || money.value().compareTo(min) >= 0) && (max == null || money.value().compareTo(max) <= 0);
    }
}
