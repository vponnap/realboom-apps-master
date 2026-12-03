package com.railcab.ims.replenishment.repository.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

import com.railcab.ims.replenishment.persistence.jpa.ReplenishmentProposalEntity;

interface ReplenishmentProposalJpaSpringRepository extends JpaRepository<ReplenishmentProposalEntity, String> {
}
