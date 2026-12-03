package com.railcab.reports.execution.queue.repository.jpa;

import java.time.Duration;
import java.time.Instant;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.railcab.reports.execution.queue.repository.ReportLockRepository;

/** PostgreSQL adapter: {@code INSERT ... ON CONFLICT DO NOTHING} on the key is the atomic compare-and-set. */
@Repository
@ConditionalOnProperty(prefix = "railcab.reports.persistence", name = "type", havingValue = "jpa")
public class ReportLockJpaRepositoryAdapter implements ReportLockRepository {

    private final ReportLockJpaSpringRepository springRepository;

    public ReportLockJpaRepositoryAdapter(ReportLockJpaSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    @Transactional
    public boolean tryAcquire(String key, Duration ttl) {
        Instant now = Instant.now();
        springRepository.deleteExpired(key, now);
        return springRepository.insertIfFree(key, now, now.plus(ttl)) == 1;
    }

    @Override
    @Transactional
    public void release(String key) {
        springRepository.deleteById(key);
    }
}
