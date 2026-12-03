package com.railcab.ims.outbound.repository.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

import com.railcab.ims.outbound.persistence.jpa.OutboundOrderEntity;

interface OutboundOrderJpaSpringRepository extends JpaRepository<OutboundOrderEntity, String> {
}
