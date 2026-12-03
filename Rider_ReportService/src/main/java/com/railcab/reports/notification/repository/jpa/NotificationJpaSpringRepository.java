package com.railcab.reports.notification.repository.jpa;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.railcab.reports.notification.persistence.jpa.NotificationEntity;

public interface NotificationJpaSpringRepository extends JpaRepository<NotificationEntity, String> {

    List<NotificationEntity> findByUserIdAndRead(String userId, boolean read);
}
