package com.railcab.wallet.application.statement;

import com.railcab.wallet.application.CallerIdentity;
import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import com.railcab.wallet.domain.model.AccountType;
import com.railcab.wallet.domain.model.AgentLink;
import com.railcab.wallet.domain.model.LinkSource;
import com.railcab.wallet.domain.model.LinkStatus;
import com.railcab.wallet.domain.port.AgentLinkRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class AgentCustomerStatementServiceTest {

    private static final String TENANT = "org-a";

    private StatementService statements;
    private AgentLinkRepository links;
    private AgentCustomerStatementService service;
    private final CallerIdentity agent = new CallerIdentity("agent-1", "AGENT", List.of("AGENT"), null, TENANT, false);

    @BeforeEach
    void setUp() {
        statements = mock(StatementService.class);
        links = mock(AgentLinkRepository.class);
        service = new AgentCustomerStatementService(statements, links);
    }

    private static AgentLink link(String agentUserId) {
        return new AgentLink(UUID.randomUUID(), TENANT, "cust-1", agentUserId, "MATRIMONY", LinkSource.AGENT_LOAD,
                LinkStatus.ACTIVE, Instant.parse("2026-01-01T00:00:00Z"), null, null);
    }

    @Test
    void aLinkedCustomersWalletStatementIsReadInTheAgentsOrganization() {
        when(links.findActive(TENANT, "cust-1")).thenReturn(Optional.of(link("agent-1")));

        service.statement(agent, "cust-1", "2026-10", null, 0, 20, "c-1");

        ArgumentCaptor<StatementService.Locator> locator = ArgumentCaptor.forClass(StatementService.Locator.class);
        verify(statements).statement(locator.capture(), eq("2026-10"), any(), eq(0), eq(20), eq("c-1"));
        assertThat(locator.getValue().tenantId()).isEqualTo(TENANT);
        assertThat(locator.getValue().ownerId()).isEqualTo("cust-1");
        assertThat(locator.getValue().type()).isEqualTo(AccountType.CUSTOMER_WALLET);
    }

    @Test
    void aCustomerLinkedToAnotherAgentIsNotFound() {
        when(links.findActive(TENANT, "cust-1")).thenReturn(Optional.of(link("agent-2")));

        assertThatThrownBy(() -> service.statement(agent, "cust-1", null, null, null, null, "c-1"))
                .isInstanceOf(WalletDomainException.class).extracting("errorCode").isEqualTo(WalletErrorCode.NOT_FOUND);
        assertThatThrownBy(() -> service.months(agent, "cust-1")).isInstanceOf(WalletDomainException.class);
        verifyNoInteractions(statements);
    }

    @Test
    void aCustomerWithoutAnActiveLinkIsNotFound() {
        when(links.findActive(TENANT, "cust-1")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.months(agent, "cust-1")).isInstanceOf(WalletDomainException.class)
                .extracting("errorCode").isEqualTo(WalletErrorCode.NOT_FOUND);
        verifyNoInteractions(statements);
    }

    @Test
    void aServiceCallerOrBlankCustomerIsRefusedWithoutLookingAnythingUp() {
        CallerIdentity service1 = new CallerIdentity("svc", "SERVICE", List.of(), null, TENANT, true);

        assertThatThrownBy(() -> service.months(service1, "cust-1")).isInstanceOf(WalletDomainException.class);
        assertThatThrownBy(() -> service.months(agent, " ")).isInstanceOf(WalletDomainException.class);
        verifyNoInteractions(links, statements);
    }
}
