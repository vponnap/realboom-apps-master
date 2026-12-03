package com.rider.customerservice.corporate.dto;

import com.rider.customerservice.shared.money.Money;

/**
 * Ported from Rider_BookingsAPI's corporate/dto/CreateCorporateRequest.java. {@code creditLimit} is {@code {code, value}}
 * (a legacy bare number is read in the deployment currency); missing means no credit (zero).
 */
public record CreateCorporateRequest(
        String name,
        String gstin,
        String billingEmail,
        String contactPhone,
        Money creditLimit
) {
}
