package com.railcab.ims.integration.repository.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

import com.railcab.ims.enums.ImsEnums.IntegrationMessageStatus;
import com.railcab.ims.integration.persistence.jpa.InboundIntegrationMessageEntity;

interface InboundIntegrationMessageJpaSpringRepository extends JpaRepository<InboundIntegrationMessageEntity, String> {
    long countByStatus(IntegrationMessageStatus status);
}
