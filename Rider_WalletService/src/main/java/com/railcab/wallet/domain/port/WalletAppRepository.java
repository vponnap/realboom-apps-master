package com.railcab.wallet.domain.port;

import com.railcab.wallet.domain.model.WalletApp;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Apps allowed to use the wallet. */
public interface WalletAppRepository {

    /** @return every app, ordered by code */
    List<WalletApp> findAll();

    Optional<WalletApp> findByCode(String appCode);

    /** Stores a new app configuration; the code must not exist yet. */
    WalletApp create(WalletApp app, java.time.Instant now);

    /**
     * Stores a new app configuration unless the code already exists (insert-if-absent, safe when two instances race).
     * An existing row is never touched.
     *
     * @return true when a row was created, false when the code already existed
     */
    boolean createIfAbsent(WalletApp app, Instant now);

    /**
     * Updates an app. Fails with a concurrency exception when the stored version moved on meanwhile.
     *
     * @return the stored app with its new version
     */
    WalletApp update(WalletApp app, Instant now);
}
