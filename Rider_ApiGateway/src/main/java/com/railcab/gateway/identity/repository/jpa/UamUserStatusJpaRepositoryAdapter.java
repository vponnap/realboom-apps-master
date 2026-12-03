package com.railcab.gateway.identity.repository.jpa;

import com.railcab.gateway.identity.IdentityConstants;
import com.railcab.gateway.identity.UamUserStatusRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

@Repository
@ConditionalOnProperty(prefix = "railcab.gateway.persistence", name = "type", havingValue = "postgres")
class UamUserStatusJpaRepositoryAdapter implements UamUserStatusRepository {

    private final GatewayUamUserJpaSpringRepository springRepository;

    UamUserStatusJpaRepositoryAdapter(GatewayUamUserJpaSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public boolean isActive(String userId) {
        return springRepository.existsByIdAndStatus(userId, IdentityConstants.ACTIVE_STATUS);
    }
}
