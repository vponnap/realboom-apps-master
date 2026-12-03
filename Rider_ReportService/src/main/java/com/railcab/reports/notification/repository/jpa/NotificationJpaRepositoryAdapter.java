package com.railcab.reports.notification.repository.jpa;

import java.util.List;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.reports.notification.model.Notification;
import com.railcab.reports.notification.persistence.jpa.NotificationEntity;
import com.railcab.reports.notification.repository.NotificationRepository;

@Repository
@ConditionalOnProperty(prefix = "railcab.reports.persistence", name = "type", havingValue = "jpa")
public class NotificationJpaRepositoryAdapter implements NotificationRepository {

    private final NotificationJpaSpringRepository springRepository;

    public NotificationJpaRepositoryAdapter(NotificationJpaSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public Notification create(Notification notification) {
        return toDomain(springRepository.save(toEntity(notification)));
    }

    @Override
    public Notification update(Notification notification) {
        return toDomain(springRepository.save(toEntity(notification)));
    }

    @Override
    public List<Notification> findUnreadByUserId(String userId) {
        return springRepository.findByUserIdAndRead(userId, false).stream().map(this::toDomain).toList();
    }

    @Override
    public Optional<Notification> findById(String id) {
        return springRepository.findById(id).map(this::toDomain);
    }

    private Notification toDomain(NotificationEntity entity) {
        return Notification.builder()
                .id(entity.getId())
                .userId(entity.getUserId())
                .title(entity.getTitle())
                .message(entity.getMessage())
                .module(entity.getModule())
                .type(entity.getType())
                .read(entity.isRead())
                .createdAt(entity.getCreatedAt())
                .build();
    }

    private NotificationEntity toEntity(Notification notification) {
        return NotificationEntity.builder()
                .id(notification.getId())
                .userId(notification.getUserId())
                .title(notification.getTitle())
                .message(notification.getMessage())
                .module(notification.getModule())
                .type(notification.getType())
                .read(notification.isRead())
                .createdAt(notification.getCreatedAt())
                .build();
    }
}
