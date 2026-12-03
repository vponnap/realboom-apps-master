package com.railcab.ims.returns.repository.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

import com.railcab.ims.returns.persistence.jpa.ReturnOrderEntity;

interface ReturnOrderJpaSpringRepository extends JpaRepository<ReturnOrderEntity, String> {
}
