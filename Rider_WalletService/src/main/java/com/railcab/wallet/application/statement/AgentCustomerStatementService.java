package com.railcab.wallet.application.statement;

import com.railcab.wallet.application.CallerIdentity;
import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import com.railcab.wallet.domain.model.AccountType;
import com.railcab.wallet.domain.model.AgentLink;
import com.railcab.wallet.domain.port.AgentLinkRepository;
import org.springframework.stereotype.Service;

/**
 * The monthly credit/debit statement of a customer's wallet, for the agent the customer is linked to. The customer must have
 * an ACTIVE link to the calling agent in the agent's own organization; anyone else gets the same NOT_FOUND as for an unknown
 * customer, so the call never reveals whether a person exists.
 */
@Service
public class AgentCustomerStatementService {

    private final StatementService statements;
    private final AgentLinkRepository links;

    public AgentCustomerStatementService(StatementService statements, AgentLinkRepository links) {
        this.statements = statements;
        this.links = links;
    }

    /** @return one month of the linked customer's wallet, with opening/closing balance, totals and the lines */
    public StatementView statement(CallerIdentity agent, String customerUserId, String month, String app, Integer page,
                                   Integer size, String correlationId) {
        return statements.statement(locator(agent, customerUserId), month, app, page, size, correlationId);
    }

    /** @return the months in which the linked customer's wallet has activity, newest first */
    public StatementView.Months months(CallerIdentity agent, String customerUserId) {
        return statements.months(locator(agent, customerUserId));
    }

    private StatementService.Locator locator(CallerIdentity agent, String customerUserId) {
        if (agent.service() || customerUserId == null || customerUserId.isBlank()) {
            throw notFound();
        }
        AgentLink link = links.findActive(agent.tenantId(), customerUserId).orElseThrow(AgentCustomerStatementService::notFound);
        if (!agent.userId().equals(link.agentUserId())) {
            throw notFound();
        }
        return StatementService.Locator.owned(agent.tenantId(), customerUserId, AccountType.CUSTOMER_WALLET);
    }

    private static WalletDomainException notFound() {
        return new WalletDomainException(WalletErrorCode.NOT_FOUND, "Customer not found");
    }
}
