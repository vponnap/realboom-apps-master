package com.rider.customerservice.support.repository.jpa;

import com.rider.customerservice.support.entity.SupportTicketEntity;
import com.rider.customerservice.support.repository.SupportTicketRepository;
import com.rider.customerservice.security.TenantAccess;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/** JPA/Postgres adapter for {@link SupportTicketRepository}. */
@Repository
@RequiredArgsConstructor
class SupportTicketRepositoryImpl implements SupportTicketRepository {

    private final JpaSupportTicketRepository jpaRepository;

    @Override
    public SupportTicketEntity save(SupportTicketEntity ticket) {
        return jpaRepository.save(ticket);
    }

    @Override
    public Optional<SupportTicketEntity> findById(String ticketId) {
        return jpaRepository.findById(ticketId).filter(t -> TenantAccess.canSee(t.getTenantId()));
    }

    @Override
    public List<SupportTicketEntity> findTop50ByUserIdOrderByCreatedAtDesc(String userId) {
        return jpaRepository.findTop50ByUserIdOrderByCreatedAtDesc(userId).stream()
                .filter(t -> TenantAccess.canSee(t.getTenantId()))
                .toList();
    }

    @Override
    public void deleteByUserId(String userId) {
        jpaRepository.deleteByUserId(userId);
    }
}
