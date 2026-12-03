package com.railcab.ims.valuation.repository.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

import com.railcab.ims.valuation.persistence.jpa.CostMethodPolicyEntity;

interface CostMethodPolicyJpaSpringRepository extends JpaRepository<CostMethodPolicyEntity, String> {
}
