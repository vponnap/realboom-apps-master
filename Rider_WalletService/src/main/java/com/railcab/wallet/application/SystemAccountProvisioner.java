package com.railcab.wallet.application;

import com.railcab.wallet.domain.model.WalletApp;
import com.railcab.wallet.domain.port.AccountRepository;
import com.railcab.wallet.domain.port.WalletAppRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;

/**
 * Makes sure an organization has its per-app SYSTEM ledger accounts for every configured wallet app. Apps are platform-wide but
 * system accounts belong to an organization, so an organization other than the default one has none until something posts for
 * it; this creates them (idempotently) when its administrator opens the System accounts screen.
 */
@Service
public class SystemAccountProvisioner {

    private final AccountRepository accounts;
    private final WalletAppRepository apps;
    private final Clock clock;

    public SystemAccountProvisioner(AccountRepository accounts, WalletAppRepository apps, Clock clock) {
        this.accounts = accounts;
        this.apps = apps;
        this.clock = clock;
    }

    /** Creates every missing per-app system account of the organization, for every configured app. */
    @Transactional
    public void ensureForTenant(String tenantId) {
        for (WalletApp app : apps.findAll()) {
            SystemAccountProvisioning.ensureForApp(accounts, tenantId, app.appCode(), clock.instant());
        }
    }
}
