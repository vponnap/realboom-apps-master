package com.railcab.ims.integration.repository.jpa;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.railcab.ims.integration.persistence.jpa.DeadLetterMessageEntity;

interface DeadLetterMessageJpaSpringRepository extends JpaRepository<DeadLetterMessageEntity, String> {
    List<DeadLetterMessageEntity> findByResolvedFalse();

    long countByResolvedFalse();
}
