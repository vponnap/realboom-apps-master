package com.matrimonial.api.repository.mapper;

import com.matrimonial.api.domain.CreditPack;
import com.matrimonial.api.repository.document.CreditPackDocument;
import org.springframework.stereotype.Component;

@Component
public class CreditPackMapper {

    public CreditPackDocument toDocument(CreditPack pack) {
        if (pack == null) {
            return null;
        }
        return CreditPackDocument.builder()
                .id(pack.getId())
                .name(pack.getName())
                .creditType(pack.getCreditType())
                .creditAmount(pack.getCreditAmount())
                .price(pack.getPrice())
                .currency(pack.getCurrency())
                .active(pack.isActive())
                .createdAt(pack.getCreatedAt())
                .build();
    }

    public CreditPack toDomain(CreditPackDocument document) {
        if (document == null) {
            return null;
        }
        return CreditPack.builder()
                .id(document.getId())
                .name(document.getName())
                .creditType(document.getCreditType())
                .creditAmount(document.getCreditAmount())
                .price(document.getPrice())
                .currency(document.getCurrency())
                .active(document.isActive())
                .createdAt(document.getCreatedAt())
                .build();
    }
}
