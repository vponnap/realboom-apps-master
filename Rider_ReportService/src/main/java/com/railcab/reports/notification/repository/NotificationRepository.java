package com.railcab.reports.notification.repository;

import java.util.List;
import java.util.Optional;

import com.railcab.reports.notification.model.Notification;

/**
 * Store-agnostic port for {@link Notification} persistence. Implemented by
 * {@code NotificationMongoRepositoryAdapter} (default) or
 * {@code NotificationJpaRepositoryAdapter}, selected by
 * {@code railcab.reports.persistence.type} (mongo | jpa).
 *
 * <p>The 30-day TTL index on {@code createdAt} (Mongo-only auto-expiry) has no JPA/relational
 * equivalent -- the JPA adapter does not expire old notifications; a scheduled cleanup job would
 * be needed for parity if the jpa profile is used in a long-running deployment.
 */
public interface NotificationRepository {

    Notification create(Notification notification);

    Notification update(Notification notification);

    List<Notification> findUnreadByUserId(String userId);

    Optional<Notification> findById(String id);
}
