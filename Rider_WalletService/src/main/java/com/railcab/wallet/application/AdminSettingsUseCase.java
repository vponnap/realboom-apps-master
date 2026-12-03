package com.railcab.wallet.application;

import com.railcab.wallet.application.view.AccountView;
import com.railcab.wallet.application.view.AgentLinkView;
import com.railcab.wallet.application.view.WalletAppView;
import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import com.railcab.wallet.domain.model.Account;
import com.railcab.wallet.domain.model.AccountKey;
import com.railcab.wallet.domain.model.AccountStatus;
import com.railcab.wallet.domain.model.AccountType;
import com.railcab.wallet.domain.model.AgentLink;
import com.railcab.wallet.domain.model.LinkSource;
import com.railcab.wallet.domain.model.LinkStatus;
import com.railcab.wallet.domain.model.Money;
import com.railcab.wallet.domain.model.WalletApp;
import com.railcab.wallet.domain.port.AccountRepository;
import com.railcab.wallet.domain.port.AgentLinkRepository;
import com.railcab.wallet.domain.port.FloatTermsRepository;
import com.railcab.wallet.domain.port.UserDirectory;
import com.railcab.wallet.domain.port.WalletAppRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static com.railcab.wallet.application.WalletApplicationConstants.*;

/**
 * Admin changes that are not journals: agent credit limit, account freeze, apps and agent links.
 * Each runs in one short transaction and writes a {@code wallet-admin-action} event with before/after.
 * Apps use optimistic versions: a stale {@code version} is refused (409 VALIDATION_ERROR).
 */
@Service
public class AdminSettingsUseCase {

    private final AccountRepository accounts;
    private final WalletAppRepository apps;
    private final AgentLinkRepository links;
    private final UserDirectory directory;
    private final AppPolicy appPolicy;
    private final AdminAuditRecorder audit;
    private final WalletSettings settings;
    private final Clock clock;
    private final FloatTermsRepository floatTerms;
    private final TransactionTemplate tx;

    public AdminSettingsUseCase(AccountRepository accounts, WalletAppRepository apps,
                                AgentLinkRepository links, UserDirectory directory, AppPolicy appPolicy,
                                AdminAuditRecorder audit, WalletSettings settings, Clock clock,
                                PlatformTransactionManager transactionManager, FloatTermsRepository floatTerms) {
        this.accounts = accounts;
        this.apps = apps;
        this.links = links;
        this.directory = directory;
        this.appPolicy = appPolicy;
        this.audit = audit;
        this.settings = settings;
        this.clock = clock;
        this.floatTerms = floatTerms;
        this.tx = new TransactionTemplate(transactionManager);
    }

    /**
     * Sets the credit limit of an agent's or partner's float (creates the float account when needed), records who set it, when and
     * why next to the float, and audits the change with before/after.
     */
    public AccountView setCreditLimit(CallerIdentity admin, String correlationId, WalletCommands.CreditLimit command) {
        String agentUserId = Inputs.required(command.agentUserId(), "agentUserId");
        String reason = Inputs.required(command.reason(), "reason");
        Money limit = Inputs.amount(command.creditLimit(), "creditLimit");
        if (limit.isNegative()) {
            throw Inputs.invalid("creditLimit must not be negative");
        }
        return tx.execute(status -> {
            Instant now = clock.instant();
            UUID id = accounts.ensure(AccountKey.party(admin.tenantId(), AccountType.AGENT_FLOAT, agentUserId), now);
            Account before = accounts.lock(id);
            if (before.balance().lessThan(limit.negate())) {
                throw Inputs.invalid("The agent's float is already below minus the new limit");
            }
            Account after = before.withCreditLimit(limit, now);
            accounts.update(after);
            floatTerms.recordCreditLimit(admin.tenantId(), id, admin.userId(), reason, now);
            audit.record(admin, ACTION_CREDIT_LIMIT, TARGET_ACCOUNT, id.toString(),
                    Map.of(KEY_CREDIT_LIMIT, before.creditLimit().toString()),
                    Map.of(KEY_CREDIT_LIMIT, limit.toString()), reason, correlationId);
            return AccountView.of(after);
        });
    }

    /** Freezes or unfreezes a customer or agent account. */
    public AccountView setAccountStatus(CallerIdentity admin, String correlationId,
                                        WalletCommands.AccountStatusChange command) {
        UUID accountId = Inputs.pathId(command.accountId(), "Account");
        AccountStatus target = Inputs.requiredEnum(AccountStatus.class, command.status(), "status");
        String reason = Inputs.required(command.reason(), "reason");
        if (target == AccountStatus.CLOSED) {
            throw Inputs.invalid("status must be ACTIVE or FROZEN");
        }
        // Read outside the transaction: an account must never be loaded in the same transaction before it is locked.
        Account existing = accounts.findById(accountId).filter(a -> a.tenantId().equals(admin.tenantId()))
                .orElseThrow(() -> new WalletDomainException(WalletErrorCode.NOT_FOUND, "Account not found"));
        if (existing.isSystem()) {
            throw Inputs.invalid("System accounts can not be frozen");
        }
        return tx.execute(status -> {
            Account locked = accounts.lock(accountId);
            Account after = locked.withStatus(target, clock.instant());
            accounts.update(after);
            audit.record(admin, ACTION_ACCOUNT_STATUS, TARGET_ACCOUNT, accountId.toString(),
                    Map.of(KEY_STATUS, locked.status().name()), Map.of(KEY_STATUS, target.name()), reason,
                    correlationId);
            return AccountView.of(after);
        });
    }

    /** Updates an app's flags; {@code version} must match the stored one. */
    /**
     * The applications registered in UAM that have no wallet configuration yet, so an admin can pick one to configure.
     * Asks UAM before anything else; an outage there surfaces as DOWNSTREAM_UNAVAILABLE, never as an empty list.
     */
    /** The caller's organization's departments with their heads, so credits can be added to a head directly. */
    public java.util.List<com.railcab.wallet.domain.model.DepartmentHead> departmentHeads(CallerIdentity admin) {
        return directory.departmentHeads(admin.tenantId());
    }

    public java.util.List<com.railcab.wallet.domain.model.DirectoryApplication> availableApps(CallerIdentity admin) {
        TenantRules.requirePlatform(admin.tenantId(), settings.defaultTenant());
        java.util.Set<String> configured = new java.util.HashSet<>();
        apps.findAll().forEach(a -> configured.add(a.appCode()));
        return directory.applications(admin.tenantId()).stream().filter(a -> !configured.contains(a.code())).toList();
    }

    /**
     * Gives a UAM application a wallet configuration. The code must be a registered, active UAM application and not
     * configured yet, so a typo or a made-up code can never become an app that issues or spends credits.
     */
    public WalletAppView createApp(CallerIdentity admin, String correlationId, WalletCommands.AppCreate input) {
        TenantRules.requirePlatform(admin.tenantId(), settings.defaultTenant());
        String appCode = Inputs.required(input.appCode(), "appCode").trim().toUpperCase(java.util.Locale.ROOT);
        String displayName = Inputs.required(input.displayName(), "displayName");
        // The directory is asked before the transaction opens: no database transaction is held across the HTTP call.
        boolean registered = directory.applications(admin.tenantId()).stream().anyMatch(a -> a.code().equalsIgnoreCase(appCode));
        if (!registered) {
            throw Inputs.invalid("appCode " + appCode + " is not an active application registered in the user service");
        }
        return tx.execute(status -> {
            if (apps.findByCode(appCode).isPresent()) {
                throw Inputs.invalid("App " + appCode + " already has a wallet configuration");
            }
            WalletApp saved = apps.create(new WalletApp(appCode, displayName, input.enabled(), input.canIssue(),
                    input.canConsume(), 0), clock.instant());
            SystemAccountProvisioning.ensureForApp(accounts, admin.tenantId(), appCode, clock.instant());
            audit.record(admin, ACTION_APP_CREATE, TARGET_APP, appCode, null, appState(saved), null, correlationId);
            return WalletAppView.of(saved);
        });
    }

    public WalletAppView updateApp(CallerIdentity admin, String correlationId, String appCode,
                                   WalletCommands.AppUpdate input) {
        TenantRules.requirePlatform(admin.tenantId(), settings.defaultTenant());
        String displayName = Inputs.required(input.displayName(), "displayName");
        return tx.execute(status -> {
            WalletApp before = appPolicy.requireKnown(appCode);
            requireVersion(before.version(), input.version());
            WalletApp saved = apps.update(new WalletApp(before.appCode(), displayName, input.enabled(),
                    input.canIssue(), input.canConsume(), before.version()), clock.instant());
            audit.record(admin, ACTION_APP_UPDATE, TARGET_APP, appCode, appState(before), appState(saved), null,
                    correlationId);
            return WalletAppView.of(saved);
        });
    }

    /** Reassigns (to a new agent) or ends an ACTIVE agent link. */
    public AgentLinkView updateLink(CallerIdentity admin, String correlationId, String linkId,
                                    WalletCommands.LinkUpdate input) {
        UUID id = Inputs.pathId(linkId, "Agent link");
        String action = Inputs.required(input.action(), "action").toUpperCase(java.util.Locale.ROOT);
        String reason = Inputs.required(input.reason(), "reason");
        if (!LINK_ACTION_REASSIGN.equals(action) && !LINK_ACTION_END.equals(action)) {
            throw Inputs.invalid("action must be REASSIGN or END");
        }
        String newAgent = LINK_ACTION_REASSIGN.equals(action) ? Inputs.required(input.newAgentUserId(), "newAgentUserId") : null;
        if (newAgent != null && !directory.exists(newAgent)) {
            throw Inputs.invalid("newAgentUserId is not a known user");
        }
        if (newAgent != null && directory.notInOrganization(admin.tenantId(), java.util.List.of(newAgent)).contains(newAgent)) {
            throw Inputs.invalid("newAgentUserId is not a known user");
        }
        return tx.execute(status -> {
            Instant now = clock.instant();
            AgentLink before = links.findById(id).filter(l -> l.tenantId().equals(admin.tenantId()))
                    .orElseThrow(() -> new WalletDomainException(WalletErrorCode.NOT_FOUND, "Agent link not found"));
            if (before.status() != LinkStatus.ACTIVE) {
                throw Inputs.invalid("Only an ACTIVE link can be changed");
            }
            AgentLink ended = before.end(now, admin.userId());
            links.update(ended);
            AgentLink result = ended;
            if (newAgent != null) {
                if (newAgent.equals(before.agentUserId()) || newAgent.equals(before.customerUserId())) {
                    throw Inputs.invalid("newAgentUserId must be another agent");
                }
                AgentLink fresh = new AgentLink(UUID.randomUUID(), before.tenantId(), before.customerUserId(), newAgent,
                        before.appCode(), LinkSource.ADMIN, LinkStatus.ACTIVE, now, null, null);
                if (!links.insertIfNoActive(fresh)) {
                    throw new WalletDomainException(WalletErrorCode.VALIDATION_ERROR,
                            "The customer was linked to another agent meanwhile");
                }
                result = fresh;
            }
            audit.record(admin, newAgent != null ? ACTION_LINK_REASSIGN : ACTION_LINK_END, TARGET_LINK, id.toString(),
                    Map.of(KEY_AGENT_USER_ID, before.agentUserId(), KEY_STATUS, before.status().name()),
                    newAgent != null ? Map.of(KEY_AGENT_USER_ID, newAgent, KEY_LINK_ID, result.id().toString())
                            : Map.of(KEY_STATUS, LinkStatus.ENDED.name()),
                    reason, correlationId);
            return AgentLinkView.of(result);
        });
    }

    private static void requireVersion(long stored, long supplied) {
        if (stored != supplied) {
            throw new StaleVersionException("This record was changed by someone else; reload and try again");
        }
    }

    private static Map<String, Object> appState(WalletApp a) {
        return Metadata.of("displayName", a.displayName(), "enabled", a.enabled(), "canIssue", a.canIssue(),
                "canConsume", a.canConsume(), "version", a.version());
    }
}
