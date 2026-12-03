package com.railcab.wallet.application;

import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import com.railcab.wallet.domain.model.WalletApp;
import com.railcab.wallet.domain.port.WalletAppRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.Optional;

/**
 * Checks an app code against the local app registry ({@code wallet_app}).
 *
 * <p>Apps are registered automatically from UAM applications ({@link WalletAppRegistrar}). The issuer, consumer and enabled
 * checks therefore try to register an unknown code once (UAM lists it as an active application) before refusing it. That
 * lookup is an HTTP call, so it is skipped whenever a database transaction is open; {@link #requireKnown} never does it.
 * The internal endpoints call these checks before their posting transaction opens.
 */
@Component
public class AppPolicy {

    private final WalletAppRepository apps;
    private final WalletAppRegistrar registrar;

    @Autowired
    public AppPolicy(WalletAppRepository apps, WalletAppRegistrar registrar) {
        this.apps = apps;
        this.registrar = registrar;
    }

    /** Policy without lazy registration. */
    public AppPolicy(WalletAppRepository apps) {
        this(apps, null);
    }

    /** @return the app, which must exist (enabled or not); never calls UAM */
    public WalletApp requireKnown(String appCode) {
        return apps.findByCode(appCode).orElseThrow(() -> unknown(appCode));
    }

    /** @return the app, which must be enabled and allowed to issue credits */
    public WalletApp requireIssuer(String appCode) {
        WalletApp app = resolve(appCode);
        if (!app.enabled() || !app.canIssue()) {
            throw new WalletDomainException(WalletErrorCode.APP_NOT_ENABLED,
                    "App " + appCode + " may not issue wallet credits");
        }
        return app;
    }

    /** @return the app, which must be enabled and allowed to consume credits */
    public WalletApp requireConsumer(String appCode) {
        WalletApp app = resolve(appCode);
        if (!app.enabled() || !app.canConsume()) {
            throw new WalletDomainException(WalletErrorCode.APP_NOT_ENABLED,
                    "App " + appCode + " may not consume wallet credits");
        }
        return app;
    }

    /** @return the app, which must be enabled */
    public WalletApp requireEnabled(String appCode) {
        WalletApp app = resolve(appCode);
        if (!app.enabled()) {
            throw new WalletDomainException(WalletErrorCode.APP_NOT_ENABLED, "App " + appCode + " is disabled");
        }
        return app;
    }

    /** The app; an unknown code is first registered from UAM when no transaction is open, else refused. */
    private WalletApp resolve(String appCode) {
        Optional<WalletApp> found = apps.findByCode(appCode);
        if (found.isEmpty() && registrar != null && !TransactionSynchronizationManager.isActualTransactionActive()
                && registrar.registerOne(appCode)) {
            found = apps.findByCode(appCode);
        }
        return found.orElseThrow(() -> unknown(appCode));
    }

    private static WalletDomainException unknown(String appCode) {
        return new WalletDomainException(WalletErrorCode.APP_NOT_ENABLED, "Unknown app " + appCode);
    }
}
