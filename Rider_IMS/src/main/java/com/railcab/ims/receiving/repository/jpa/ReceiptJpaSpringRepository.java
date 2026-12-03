package com.railcab.ims.receiving.repository.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

import com.railcab.ims.receiving.persistence.jpa.ReceiptEntity;

interface ReceiptJpaSpringRepository extends JpaRepository<ReceiptEntity, String> {
}
