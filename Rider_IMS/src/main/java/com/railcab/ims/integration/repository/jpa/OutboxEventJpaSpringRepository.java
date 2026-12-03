package com.railcab.ims.integration.repository.jpa;

import java.time.Instant;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.railcab.ims.integration.persistence.jpa.OutboxEventEntity;

interface OutboxEventJpaSpringRepository extends JpaRepository<OutboxEventEntity, String> {

    Page<OutboxEventEntity> findByOccurredAtAfterOrderByOccurredAtAsc(Instant since, Pageable pageable);

    long countByOccurredAtAfter(Instant since);

    @Query("SELECT o FROM OutboxEventEntity o ORDER BY o.occurredAt ASC")
    List<OutboxEventEntity> findAllOrderByOccurredAtAsc(Pageable pageable);
}
