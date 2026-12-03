package com.rider.customerservice.support.repository;

import com.rider.customerservice.support.entity.SupportTicketEntity;

import java.util.List;
import java.util.Optional;

/**
 * Database-agnostic persistence port for support tickets. Implementations (e.g.
 * {@code jpa.SupportTicketRepositoryImpl}) own the storage-specific details, so callers can
 * swap the backing store without touching the service layer.
 * <p>
 * findTop50ByUserIdOrderByCreatedAtDesc/deleteByUserId ported verbatim from
 * Rider_BookingsAPI's support/repository/SupportTicketRepositoryPort.java.
 */
public interface SupportTicketRepository {

    SupportTicketEntity save(SupportTicketEntity ticket);

    Optional<SupportTicketEntity> findById(String ticketId);

    List<SupportTicketEntity> findTop50ByUserIdOrderByCreatedAtDesc(String userId);

    void deleteByUserId(String userId);
}
