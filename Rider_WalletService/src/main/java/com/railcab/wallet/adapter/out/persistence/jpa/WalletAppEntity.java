package com.railcab.wallet.adapter.out.persistence.jpa;

import com.railcab.wallet.domain.model.WalletApp;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;

/** Row of {@code wallet_app}. */
@Entity
@Table(name = "wallet_app")
public class WalletAppEntity {

    @Id
    @Column(name = "app_code", length = 32)
    private String appCode;
    @Column(name = "display_name", nullable = false, length = 100)
    private String displayName;
    @Column(name = "enabled", nullable = false)
    private boolean enabled;
    @Column(name = "can_issue", nullable = false)
    private boolean canIssue;
    @Column(name = "can_consume", nullable = false)
    private boolean canConsume;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected WalletAppEntity() {
    }

    static WalletAppEntity create(WalletApp app, Instant now) {
        WalletAppEntity entity = new WalletAppEntity();
        entity.appCode = app.appCode();
        entity.createdAt = now;
        entity.apply(app, now);
        return entity;
    }

    WalletApp toDomain() {
        return new WalletApp(appCode, displayName, enabled, canIssue, canConsume, version);
    }

    void apply(WalletApp app, Instant now) {
        this.displayName = app.displayName();
        this.enabled = app.enabled();
        this.canIssue = app.canIssue();
        this.canConsume = app.canConsume();
        this.updatedAt = now;
    }
}
