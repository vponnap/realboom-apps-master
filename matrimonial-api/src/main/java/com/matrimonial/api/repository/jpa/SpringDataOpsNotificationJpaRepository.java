package com.matrimonial.api.repository.jpa;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

interface SpringDataOpsNotificationJpaRepository extends JpaRepository<OpsNotificationEntity, String> {
    List<OpsNotificationEntity> findByRead(boolean read);

    Page<OpsNotificationEntity> findByRead(boolean read, Pageable pageable);

    long countByRead(boolean read);
}
