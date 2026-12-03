package com.railcab.train.admin.commission.dto;

import com.railcab.train.common.money.Money;

import java.math.BigDecimal;

/**
 * A class commission rule as the admin screen shows it.
 *
 * @param commission_value  the percentage, for a {@code percentage} commission; null for a flat one
 * @param commission_amount the amount {@code {code, value}}, for a {@code flat} commission; null for a percentage
 */
public record TrainClassCommissionItem(Long id, String class_code, String commission_type,
                                       BigDecimal commission_value, Money commission_amount, String description,
                                       String updated_at) {
}
