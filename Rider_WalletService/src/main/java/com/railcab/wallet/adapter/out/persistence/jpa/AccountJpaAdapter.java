package com.railcab.wallet.adapter.out.persistence.jpa;

import com.railcab.wallet.adapter.out.persistence.JdbcValues;
import com.railcab.wallet.adapter.out.persistence.PersistenceConstants;
import com.railcab.wallet.adapter.out.persistence.PersistenceSql;
import com.railcab.wallet.config.WalletMoneyProperties;
import com.railcab.wallet.config.WalletProperties;
import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import com.railcab.wallet.domain.model.Account;
import com.railcab.wallet.domain.model.AccountKey;
import com.railcab.wallet.domain.model.AccountType;
import com.railcab.wallet.domain.port.AccountRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.railcab.wallet.domain.model.OwnerType;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

/**
 * PostgreSQL adapter of {@link AccountRepository}. Accounts are created with an {@code INSERT ... ON CONFLICT DO
 * NOTHING} (a concurrent creator never aborts the posting transaction) and locked with a JPA
 * {@code PESSIMISTIC_WRITE} query.
 */
@Component
public class AccountJpaAdapter implements AccountRepository {

    private final AccountJpaRepository repository;
    private final JdbcTemplate jdbc;

    private final String lockTimeoutValue;
    /** Currency written next to every amount this adapter inserts (V17). */
    private final String currency;

    public AccountJpaAdapter(AccountJpaRepository repository, JdbcTemplate jdbc, WalletProperties properties,
                             WalletMoneyProperties money) {
        this.currency = money.currency();
        this.repository = repository;
        this.jdbc = jdbc;
        this.lockTimeoutValue = properties.posting().lockTimeout().toMillis() + PersistenceConstants.LOCK_TIMEOUT_UNIT;
    }

    @Override
    public UUID ensure(AccountKey key, Instant now) {
        Optional<UUID> existing = findId(key);
        if (existing.isPresent()) {
            return existing.get();
        }
        insert(key, accountNo(key, false), now);
        existing = findId(key);
        if (existing.isEmpty()) {
            // the account number collided with another owner's (system accounts of another tenant): retry with a suffix
            insert(key, accountNo(key, true), now);
            existing = findId(key);
        }
        return existing.orElseThrow(() -> new IllegalStateException("Could not create account " + key.accountType()));
    }

    @Override
    public Account lock(UUID id) {
        setLockTimeout();
        return lockOne(id);
    }

    @Override
    public List<Account> lockAll(List<UUID> idsInLockOrder) {
        if (idsInLockOrder.isEmpty()) {
            return List.of();
        }
        setLockTimeout();
        List<Account> locked = new ArrayList<>(idsInLockOrder.size());
        for (UUID id : idsInLockOrder) {
            locked.add(lockOne(id));
        }
        return locked;
    }

    @Override
    public Set<UUID> systemAccountIds(Collection<UUID> ids) {
        if (ids.isEmpty()) {
            return Set.of();
        }
        // Plain JDBC on purpose: loading the entities here would put them in the persistence context before they are
        // locked, and the locking query would then hand back that unlocked snapshot.
        String idArray = ids.stream().map(UUID::toString)
                .collect(Collectors.joining(PersistenceConstants.ARRAY_SEPARATOR, PersistenceConstants.ARRAY_OPEN,
                        PersistenceConstants.ARRAY_CLOSE));
        return new HashSet<>(jdbc.query(PersistenceSql.ACCOUNT_IDS_OF_OWNER_TYPE, (rs, n) -> JdbcValues.uuid(rs, "id"),
                OwnerType.SYSTEM.name(), idArray));
    }

    /**
     * Hibernate's Postgres dialect cannot express a lock wait limit, so it is set on the transaction itself (SET LOCAL
     * semantics): every lock wait in this transaction fails with SQLSTATE 55P03 after the timeout.
     */
    private void setLockTimeout() {
        jdbc.queryForObject(PersistenceSql.SET_LOCAL_SETTING, String.class, PersistenceConstants.SETTING_LOCK_TIMEOUT,
                lockTimeoutValue);
    }

    private Account lockOne(UUID id) {
        return repository.lockById(id).map(AccountEntity::toDomain)
                .orElseThrow(() -> new WalletDomainException(WalletErrorCode.NOT_FOUND, "Account not found"));
    }

    @Override
    public void update(Account account) {
        AccountEntity entity = repository.findById(account.id())
                .orElseThrow(() -> new IllegalStateException("Account " + account.id() + " vanished"));
        entity.apply(account);
    }

    @Override
    public Optional<Account> find(AccountKey key) {
        return findId(key).flatMap(repository::findById).map(AccountEntity::toDomain);
    }

    @Override
    public Optional<Account> findById(UUID id) {
        return repository.findById(id).map(AccountEntity::toDomain);
    }

    private Optional<UUID> findId(AccountKey key) {
        List<UUID> ids = jdbc.query(PersistenceSql.ACCOUNT_ID_BY_KEY, (rs, n) -> JdbcValues.uuid(rs, "id"),
                key.tenantId(), key.ownerType().name(), key.ownerId(), key.accountType().name(),
                key.appCode() == null ? "" : key.appCode());
        return ids.stream().findFirst();
    }

    private void insert(AccountKey key, String accountNo, Instant now) {
        jdbc.update(PersistenceSql.ACCOUNT_INSERT_IF_ABSENT, UUID.randomUUID(), accountNo, key.ownerType().name(),
                key.ownerId(), key.accountType().name(), key.appCode(), key.tenantId(),
                key.accountType().normalSide().name(), JdbcValues.ts(now), JdbcValues.ts(now), currency, currency);
    }

    private static String accountNo(AccountKey key, boolean withSuffix) {
        AccountType type = key.accountType();
        String sep = PersistenceConstants.ACCOUNT_NO_SEPARATOR;
        String base;
        if (type.ownerType() == com.railcab.wallet.domain.model.OwnerType.SYSTEM) {
            base = type.accountNoPrefix() + (key.appCode() == null ? "" : sep + key.appCode().toUpperCase(Locale.ROOT));
            if (withSuffix) {
                base = base + sep + randomHex(PersistenceConstants.ACCOUNT_NO_SUFFIX);
            }
        } else {
            base = type.accountNoPrefix() + sep + randomHex(PersistenceConstants.ACCOUNT_NO_RANDOM);
        }
        return base.length() > PersistenceConstants.ACCOUNT_NO_MAX
                ? base.substring(0, PersistenceConstants.ACCOUNT_NO_MAX) : base;
    }

    private static String randomHex(int chars) {
        byte[] bytes = new byte[(chars + 1) / 2];
        ThreadLocalRandom.current().nextBytes(bytes);
        return HexFormat.of().withUpperCase().formatHex(bytes).substring(0, chars);
    }
}
