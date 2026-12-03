package com.railcab.config.outbox.repository;

import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import com.railcab.config.outbox.persistence.ConfigOutbox;

/** Spring Data repository behind {@link ConfigOutboxJpaAdapter}. */
public interface ConfigOutboxJpaRepository extends JpaRepository<ConfigOutbox, Long> {

    List<ConfigOutbox> findByPublishedAtIsNullOrderByIdAsc(Pageable pageable);

    long countByPublishedAtIsNull();
}
