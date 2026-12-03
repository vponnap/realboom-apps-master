package com.matrimonial.api.repository.mapper;

import com.matrimonial.api.domain.CreditBalance;
import com.matrimonial.api.repository.document.CreditBalanceDocument;
import org.springframework.stereotype.Component;

@Component
public class CreditBalanceMapper {

    public CreditBalanceDocument toDocument(CreditBalance balance) {
        if (balance == null) {
            return null;
        }
        return CreditBalanceDocument.builder()
                .id(balance.getId())
                .profileId(balance.getProfileId())
                .creditType(balance.getCreditType())
                .balance(balance.getBalance())
                .updatedAt(balance.getUpdatedAt())
                .build();
    }

    public CreditBalance toDomain(CreditBalanceDocument document) {
        if (document == null) {
            return null;
        }
        return CreditBalance.builder()
                .id(document.getId())
                .profileId(document.getProfileId())
                .creditType(document.getCreditType())
                .balance(document.getBalance())
                .updatedAt(document.getUpdatedAt())
                .build();
    }
}
