package com.railcab.ims.security.rbac.repository.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

import com.railcab.ims.security.rbac.persistence.jpa.SoDRuleEntity;

interface SoDRuleJpaSpringRepository extends JpaRepository<SoDRuleEntity, String> {
}
