package com.railcab.wallet.application;

import com.railcab.wallet.application.view.CustomerLookup;
import com.railcab.wallet.application.view.JournalView;
import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import com.railcab.wallet.domain.model.JournalType;
import com.railcab.wallet.domain.model.FundingSource;
import com.railcab.wallet.domain.model.Money;
import com.railcab.wallet.domain.port.UserDirectory;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Agent actions: loading credits into a customer's wallet and finding the customer to load. The UAM lookup runs
 * before the posting transaction; an idempotent retry is answered before UAM is asked at all.
 */
@Service
public class AgentWalletUseCase {

    private final PostingService posting;
    private final UserDirectory directory;
    private final AppPolicy appPolicy;
    private final IdempotencyService idempotency;
    private final WalletSettings settings;

    public AgentWalletUseCase(PostingService posting, UserDirectory directory, AppPolicy appPolicy,
                              IdempotencyService idempotency, WalletSettings settings) {
        this.posting = posting;
        this.directory = directory;
        this.appPolicy = appPolicy;
        this.idempotency = idempotency;
        this.settings = settings;
    }

    /**
     * Loads credits into a customer's wallet (design section 7.2), paid either from the agent's float or, with
     * {@code CASH_FROM_CUSTOMER}, from cash the agent took from the customer (no float needed; the cash is tracked as
     * the agent's cash-in-hand until handed over).
     *
     * @throws WalletDomainException FORBIDDEN (service caller), APP_NOT_GRANTED (app not in the token's apps
     *                               claim), APP_NOT_ENABLED, LIMIT_EXCEEDED (per load or per day),
     *                               CUSTOMER_NOT_FOUND, INSUFFICIENT_BALANCE, DOWNSTREAM_UNAVAILABLE
     */
    public JournalView load(CallerIdentity agent, String idempotencyKey, String correlationId,
                            WalletCommands.AgentLoad command) {
        requireUserCaller(agent);
        String key = idempotency.requireKey(idempotencyKey);
        String customerUserId = Inputs.required(command.customerUserId(), "customerUserId");
        String appCode = Inputs.required(command.appCode(), "appCode");
        Money amount = Inputs.positiveAmount(command.amount());
        FundingSource source = command.fundingSource() == null || command.fundingSource().isBlank()
                ? FundingSource.AGENT_FLOAT : Inputs.requiredEnum(FundingSource.class, command.fundingSource(), "fundingSource");
        if (customerUserId.equals(agent.userId())) {
            throw Inputs.invalid("An agent can not load credits into their own wallet");
        }
        CommandContext ctx = CommandContext.of(agent, key, idempotency.hash(JournalType.AGENT_LOAD, agent.userId(),
                customerUserId, amount, appCode, command.note(), source), correlationId);
        Optional<JournalView> replay = posting.findReplay(ctx);
        if (replay.isPresent()) {
            return replay.get();
        }
        if (amount.greaterThan(settings.maxPerLoad())) {
            throw new WalletDomainException(WalletErrorCode.LIMIT_EXCEEDED,
                    "A single load may not exceed " + settings.maxPerLoad() + " credits");
        }
        appPolicy.requireIssuer(appCode);
        if (!agent.hasApp(appCode)) {
            throw new WalletDomainException(WalletErrorCode.APP_NOT_GRANTED,
                    "You do not have access to app " + appCode);
        }
        if (!directory.exists(customerUserId)) {
            throw new WalletDomainException(WalletErrorCode.CUSTOMER_NOT_FOUND, "Customer not found");
        }
        OrganizationPeople.requireMember(directory, agent.tenantId(), customerUserId);
        return posting.agentLoad(ctx, agent.userId(), customerUserId, appCode, amount, command.note(),
                settings.maxDailyLoadPerAgent(), source);
    }

    /**
     * Finds customers by phone or email, with masked contact details.
     *
     * @throws WalletDomainException FORBIDDEN, VALIDATION_ERROR (query shorter than 5 characters),
     *                               DOWNSTREAM_UNAVAILABLE
     */
    public List<CustomerLookup> lookup(CallerIdentity agent, String query) {
        requireUserCaller(agent);
        String q = query == null ? "" : query.trim();
        if (q.length() < WalletApplicationConstants.MIN_LOOKUP_QUERY_LENGTH) {
            throw Inputs.invalid("Search with a phone number or email of at least 5 characters");
        }
        List<com.railcab.wallet.domain.model.DirectoryUser> found = directory.lookup(q, settings.lookupMaxResults());
        // Only people of the agent's own organization can be found (the same as "no such customer" for anyone else).
        Set<String> outsiders = OrganizationPeople.outsiders(directory, agent.tenantId(), found.stream().map(com.railcab.wallet.domain.model.DirectoryUser::userId).toList());
        return found.stream()
                .filter(u -> !outsiders.contains(u.userId()))
                .filter(u -> !u.userId().equals(agent.userId()))
                .map(u -> new CustomerLookup(u.userId(), u.displayName(), u.maskedPhone(), u.maskedEmail(),
                        u.apps() == null ? List.of() : u.apps()))
                .toList();
    }

    /**
     * Agent calls are made on behalf of a signed-in user, never by another service. Who may use the agent wallet is
     * decided by privileges (the gateway checks WALLET_AGENT_* on every call), not by a role name held here.
     *
     * @throws WalletDomainException FORBIDDEN for a service caller
     */
    public void requireUserCaller(CallerIdentity caller) {
        if (caller.service()) {
            throw new WalletDomainException(WalletErrorCode.FORBIDDEN, "A user token is required");
        }
    }
}
