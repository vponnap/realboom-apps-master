package com.railcab.ims.transfer.repository.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

import com.railcab.ims.transfer.persistence.jpa.TransferOrderEntity;

interface TransferOrderJpaSpringRepository extends JpaRepository<TransferOrderEntity, String> {
}
