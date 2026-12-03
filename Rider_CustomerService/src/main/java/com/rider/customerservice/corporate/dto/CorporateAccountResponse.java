package com.rider.customerservice.corporate.dto;

import com.rider.customerservice.corporate.entity.CorporateAccountEntity;

import com.rider.customerservice.shared.money.Money;
import com.rider.customerservice.shared.money.MoneyDefaults;

/**
 * Plain response DTO, unlike the monolith's ResponseObject.object which serialized the raw
 * JPA entity — matches this service's own no-envelope, DTO-not-entity convention. {@code creditLimit} and {@code usedCredit}
 * are {@code {code, value}} in the currency stored with each.
 */
public record CorporateAccountResponse(
        String id,
        String name,
        String gstin,
        String billingEmail,
        String contactPhone,
        Money creditLimit,
        Money usedCredit,
        Boolean active,
        String createdAt,
        String updatedAt
) {
    public static CorporateAccountResponse from(CorporateAccountEntity account) {
        return new CorporateAccountResponse(
                account.getId(),
                account.getName(),
                account.getGstin(),
                account.getBillingEmail(),
                account.getContactPhone(),
                Money.ofNullable(account.getCreditLimit(), currency(account.getCreditLimitCurrency())),
                Money.ofNullable(account.getUsedCredit(), currency(account.getUsedCreditCurrency())),
                account.getActive(),
                account.getCreatedAt() != null ? account.getCreatedAt().toString() : null,
                account.getUpdatedAt() != null ? account.getUpdatedAt().toString() : null
        );
    }

    private static String currency(String stored) {
        return stored != null ? stored : MoneyDefaults.currency();
    }
}
