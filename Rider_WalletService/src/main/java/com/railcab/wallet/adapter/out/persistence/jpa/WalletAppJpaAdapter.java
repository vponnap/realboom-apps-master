package com.railcab.wallet.adapter.out.persistence.jpa;

import com.railcab.wallet.domain.model.WalletApp;
import com.railcab.wallet.domain.port.WalletAppRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** PostgreSQL adapter of {@link WalletAppRepository}. */
@Component
public class WalletAppJpaAdapter implements WalletAppRepository {

    private final WalletAppJpaRepository repository;

    public WalletAppJpaAdapter(WalletAppJpaRepository repository) {
        this.repository = repository;
    }

    @Override
    public List<WalletApp> findAll() {
        return repository.findAllByOrderByAppCodeAsc().stream().map(WalletAppEntity::toDomain).toList();
    }

    @Override
    public Optional<WalletApp> findByCode(String appCode) {
        return appCode == null ? Optional.empty() : repository.findById(appCode).map(WalletAppEntity::toDomain);
    }

    @Override
    public WalletApp create(WalletApp app, Instant now) {
        return repository.saveAndFlush(WalletAppEntity.create(app, now)).toDomain();
    }

    @Override
    @Transactional
    public boolean createIfAbsent(WalletApp app, Instant now) {
        return repository.insertIfAbsent(app.appCode(), app.displayName(), app.enabled(), app.canIssue(),
                app.canConsume(), now) == 1;
    }

    @Override
    public WalletApp update(WalletApp app, Instant now) {
        WalletAppEntity entity = repository.findById(app.appCode())
                .orElseThrow(() -> new IllegalStateException("App " + app.appCode() + " vanished"));
        entity.apply(app, now);
        return repository.saveAndFlush(entity).toDomain();
    }
}
