package com.railcab.franchise.domain.onboarding;

import java.math.BigDecimal;

/** An amount with its ISO 4217 currency ({@code { code, value }}), as every amount of this service is kept. */
public record MoneyAmount(String code, BigDecimal value) {
}
