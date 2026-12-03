package com.matrimonial.api.repository;

import com.matrimonial.api.domain.OpsNotification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;

public interface OpsNotificationRepository {
    OpsNotification save(OpsNotification notification);

    Optional<OpsNotification> findById(String id);

    List<OpsNotification> findAll();

    Page<OpsNotification> findAll(Pageable pageable);

    List<OpsNotification> findByRead(boolean read);

    Page<OpsNotification> findByRead(boolean read, Pageable pageable);

    long countByRead(boolean read);
}
