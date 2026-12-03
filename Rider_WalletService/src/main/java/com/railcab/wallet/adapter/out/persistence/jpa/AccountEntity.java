package com.railcab.wallet.adapter.out.persistence.jpa;

import com.railcab.wallet.domain.model.Account;
import com.railcab.wallet.domain.model.AccountStatus;
import com.railcab.wallet.domain.model.AccountType;
import com.railcab.wallet.domain.model.Direction;
import com.railcab.wallet.domain.model.Money;
import com.railcab.wallet.domain.model.OwnerType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Row of {@code ledger_account}. Rows are created by {@link AccountJpaAdapter#ensure} (JDBC upsert). */
@Entity
@Table(name = "ledger_account")
public class AccountEntity {

    @Id
    private UUID id;
    @Column(name = "account_no", nullable = false, length = 32)
    private String accountNo;
    @Enumerated(EnumType.STRING)
    @Column(name = "owner_type", nullable = false, length = 16)
    private OwnerType ownerType;
    @Column(name = "owner_id", nullable = false, length = 64)
    private String ownerId;
    @Enumerated(EnumType.STRING)
    @Column(name = "account_type", nullable = false, length = 32)
    private AccountType accountType;
    @Column(name = "app_code", length = 32)
    private String appCode;
    @Column(name = "tenant_id", nullable = false, length = 64)
    private String tenantId;
    @Enumerated(EnumType.STRING)
    @Column(name = "normal_side", nullable = false, length = 6)
    private Direction normalSide;
    @Column(name = "balance", nullable = false, precision = 18, scale = 2)
    private BigDecimal balance;
    @Column(name = "credit_limit", nullable = false, precision = 18, scale = 2)
    private BigDecimal creditLimit;
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private AccountStatus status;
    @Version
    @Column(name = "version", nullable = false)
    private long version;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected AccountEntity() {
    }

    Account toDomain() {
        return new Account(id, accountNo, ownerType, ownerId, accountType, appCode, tenantId, normalSide,
                Money.of(balance), Money.of(creditLimit), status, version, createdAt, updatedAt);
    }

    /** Copies the mutable state (balance, credit limit, status, update time); the version is Hibernate's. */
    void apply(Account account) {
        this.balance = account.balance().value();
        this.creditLimit = account.creditLimit().value();
        this.status = account.status();
        this.updatedAt = account.updatedAt();
    }
}
