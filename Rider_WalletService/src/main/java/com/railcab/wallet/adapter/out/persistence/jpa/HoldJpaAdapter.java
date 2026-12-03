package com.railcab.wallet.adapter.out.persistence.jpa;

import com.railcab.wallet.config.WalletMoneyProperties;
import com.railcab.wallet.domain.model.Hold;
import com.railcab.wallet.domain.model.HoldStatus;
import com.railcab.wallet.domain.port.HoldRepository;
import jakarta.persistence.EntityManager;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** PostgreSQL adapter of {@link HoldRepository}. */
@Component
public class HoldJpaAdapter implements HoldRepository {

    private final HoldJpaRepository repository;
    private final Clock clock;
    private final EntityManager entityManager;
    /** Currency written next to every amount this adapter inserts (V17). */
    private final String currency;

    public HoldJpaAdapter(HoldJpaRepository repository, Clock clock, EntityManager entityManager,
                          WalletMoneyProperties money) {
        this.currency = money.currency();
        this.repository = repository;
        this.clock = clock;
        this.entityManager = entityManager;
    }

    @Override
    public void insert(Hold hold) {
        entityManager.persist(HoldEntity.from(hold, currency));
    }

    @Override
    public void update(Hold hold) {
        repository.findById(hold.id()).orElseThrow(() -> new IllegalStateException("Hold " + hold.id() + " vanished"))
                .apply(hold, clock.instant());
    }

    @Override
    public Optional<Hold> findById(UUID id) {
        return repository.findById(id).map(HoldEntity::toDomain);
    }

    @Override
    public Optional<Hold> findByJournal(UUID journalId) {
        return repository.findByJournal(journalId).map(HoldEntity::toDomain);
    }

    @Override
    public List<UUID> findExpiredOpen(Instant now, int limit) {
        return repository.findExpired(HoldStatus.OPEN, now, PageRequest.of(0, limit));
    }
}
