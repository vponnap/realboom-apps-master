package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.CreditPack;
import org.springframework.stereotype.Component;

@Component
class CreditPackEntityMapper {

    CreditPackEntity toEntity(CreditPack pack) {
        if (pack == null) {
            return null;
        }
        return CreditPackEntity.builder()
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

    CreditPack toDomain(CreditPackEntity entity) {
        if (entity == null) {
            return null;
        }
        return CreditPack.builder()
                .id(entity.getId())
                .name(entity.getName())
                .creditType(entity.getCreditType())
                .creditAmount(entity.getCreditAmount())
                .price(entity.getPrice())
                .currency(entity.getCurrency())
                .active(entity.isActive())
                .createdAt(entity.getCreatedAt())
                .build();
    }
}
