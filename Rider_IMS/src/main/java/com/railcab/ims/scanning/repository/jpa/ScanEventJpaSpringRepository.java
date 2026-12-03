package com.railcab.ims.scanning.repository.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

import com.railcab.ims.scanning.persistence.jpa.ScanEventEntity;

interface ScanEventJpaSpringRepository extends JpaRepository<ScanEventEntity, String> {
}
