package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.CreditBalance;
import org.springframework.stereotype.Component;

@Component
class CreditBalanceEntityMapper {

    CreditBalanceEntity toEntity(CreditBalance balance) {
        if (balance == null) {
            return null;
        }
        return CreditBalanceEntity.builder()
                .id(balance.getId())
                .profileId(balance.getProfileId())
                .creditType(balance.getCreditType())
                .balance(balance.getBalance())
                .updatedAt(balance.getUpdatedAt())
                .build();
    }

    CreditBalance toDomain(CreditBalanceEntity entity) {
        if (entity == null) {
            return null;
        }
        return CreditBalance.builder()
                .id(entity.getId())
                .profileId(entity.getProfileId())
                .creditType(entity.getCreditType())
                .balance(entity.getBalance())
                .updatedAt(entity.getUpdatedAt())
                .build();
    }
}
