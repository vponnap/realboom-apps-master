package com.railcab.wallet.application;

import java.math.BigDecimal;

import com.railcab.wallet.MutableClock;
import com.railcab.wallet.application.view.AccountView;
import com.railcab.wallet.application.view.AgentLinkView;
import com.railcab.wallet.application.view.WalletAppView;
import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import com.railcab.wallet.domain.model.AccountKey;
import com.railcab.wallet.domain.model.AccountType;
import com.railcab.wallet.domain.model.AgentLink;
import com.railcab.wallet.domain.model.DirectoryApplication;
import com.railcab.wallet.domain.model.LinkSource;
import com.railcab.wallet.domain.model.LinkStatus;
import com.railcab.wallet.domain.model.Money;
import com.railcab.wallet.domain.model.WalletApp;
import com.railcab.wallet.domain.port.UserDirectory;
import com.railcab.wallet.domain.port.WalletAppRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Admin settings: validation failures, tenant boundaries, optimistic versions and audit events. */
class AdminSettingsUseCaseTest {

    private static final String PLATFORM = "default";
    private static final String ORG_A = "org-a";

    private final MutableClock clock = new MutableClock(Instant.parse("2026-10-01T08:00:00Z"));
    private final InMemoryLedgerPorts ports = new InMemoryLedgerPorts();
    private final UserDirectory directory = mock(UserDirectory.class);
    private final WalletAppRepository apps = mock(WalletAppRepository.class);
    private final AppPolicy policy = mock(AppPolicy.class);
    private AdminSettingsUseCase useCase;

    @BeforeEach
    void setUp() {
        PlatformTransactionManager tm = mock(PlatformTransactionManager.class);
        when(policy.requireKnown(anyString())).thenReturn(new WalletApp("MATRIMONY", "Matrimony", true, true, true, 3));
        WalletSettings s = new WalletSettings(Money.of("1"), Money.of("1"), Money.of("1"), Duration.ofHours(1),
                Duration.ofHours(1), false, PLATFORM, 10, 10, 3, 10, Duration.ofSeconds(30));
        useCase = new AdminSettingsUseCase(ports.accounts, apps, ports.links, directory, policy,
                new AdminAuditRecorder(ports.outbox, clock), s, clock, tm, ports.floatTerms);
    }

    private static CallerIdentity admin(String tenant) {
        return new CallerIdentity("admin-" + tenant, "ADMIN", List.of("ADMIN"), null, tenant, false);
    }

    private void assertInvalid(Runnable call, String fragment) {
        assertThatThrownBy(call::run).isInstanceOf(WalletDomainException.class)
                .satisfies(e -> assertThat(((WalletDomainException) e).errorCode())
                        .isEqualTo(WalletErrorCode.VALIDATION_ERROR))
                .hasMessageContaining(fragment);
    }

    // ---- credit limit ----

    @Test
    void creditLimitIsSetAuditedAndRejectsBadInput() {
        AccountView view = useCase.setCreditLimit(admin(ORG_A), "c1",
                new WalletCommands.CreditLimit("agent-1", new BigDecimal("500"), "trusted"));
        assertThat(view).isNotNull();
        assertThat(ports.outboxEvents).hasSize(1);
        assertInvalid(() -> useCase.setCreditLimit(admin(ORG_A), "c", new WalletCommands.CreditLimit("a", new BigDecimal("-1"), "r")),
                "negative");
        assertInvalid(() -> useCase.setCreditLimit(admin(ORG_A), "c", new WalletCommands.CreditLimit(" ", new BigDecimal("1"), "r")),
                "agentUserId");
        assertInvalid(() -> useCase.setCreditLimit(admin(ORG_A), "c", new WalletCommands.CreditLimit("a", new BigDecimal("1"), null)),
                "reason");
        assertThat(ports.outboxEvents).hasSize(1);
    }

    @Test
    void creditLimitBelowTheCurrentOverdraftIsRefused() {
        UUID id = ports.accounts.ensure(AccountKey.party(ORG_A, AccountType.AGENT_FLOAT, "agent-1"), clock.instant());
        ports.accounts.update(ports.accounts.lock(id).withBalance(Money.of("-300"), clock.instant()));
        assertInvalid(() -> useCase.setCreditLimit(admin(ORG_A), "c",
                new WalletCommands.CreditLimit("agent-1", new BigDecimal("100"), "r")), "below minus the new limit");
        assertThat(ports.outboxEvents).isEmpty();
    }

    // ---- account status ----

    @Test
    void accountStatusRejectsClosedSystemUnknownAndOtherOrganizationAccounts() {
        UUID id = ports.accounts.ensure(AccountKey.party(ORG_A, AccountType.AGENT_FLOAT, "agent-1"), clock.instant());
        AccountView frozen = useCase.setAccountStatus(admin(ORG_A), "c",
                new WalletCommands.AccountStatusChange(id.toString(), "frozen", "fraud"));
        assertThat(frozen).isNotNull();
        assertThat(ports.outboxEvents).hasSize(1);

        assertInvalid(() -> useCase.setAccountStatus(admin(ORG_A), "c",
                new WalletCommands.AccountStatusChange(id.toString(), "CLOSED", "r")), "ACTIVE or FROZEN");
        assertThatThrownBy(() -> useCase.setAccountStatus(admin("org-b"), "c",
                new WalletCommands.AccountStatusChange(id.toString(), "ACTIVE", "r")))
                .isInstanceOf(WalletDomainException.class).hasMessageContaining("not found");
        assertThatThrownBy(() -> useCase.setAccountStatus(admin(ORG_A), "c",
                new WalletCommands.AccountStatusChange("bad-id", "ACTIVE", "r")))
                .isInstanceOf(WalletDomainException.class).hasMessageContaining("not found");
        UUID system = ports.accounts.ensure(AccountKey.system(ORG_A, AccountType.SYS_ISSUANCE, null), clock.instant());
        assertInvalid(() -> useCase.setAccountStatus(admin(ORG_A), "c",
                new WalletCommands.AccountStatusChange(system.toString(), "FROZEN", "r")), "System accounts");
    }

    // ---- apps ----

    @Test
    void appsAreManagedOnlyByThePlatformOrganization() {
        assertThatThrownBy(() -> useCase.availableApps(admin(ORG_A))).isInstanceOf(WalletDomainException.class);
        assertThatThrownBy(() -> useCase.createApp(admin(ORG_A), "c",
                new WalletCommands.AppCreate("X", "X", true, true, true))).isInstanceOf(WalletDomainException.class);
        assertThatThrownBy(() -> useCase.updateApp(admin(ORG_A), "c", "X",
                new WalletCommands.AppUpdate("X", true, true, true, 0))).isInstanceOf(WalletDomainException.class);
        verify(apps, never()).create(any(), any());
    }

    @Test
    void availableAppsExcludeConfiguredOnes() {
        when(apps.findAll()).thenReturn(List.of(new WalletApp("MATRIMONY", "M", true, true, true, 0)));
        when(directory.applications(any())).thenReturn(List.of(new DirectoryApplication("MATRIMONY", "M"),
                new DirectoryApplication("TRAIN", "Train")));
        assertThat(useCase.availableApps(admin(PLATFORM))).extracting(DirectoryApplication::code).containsExactly("TRAIN");
        when(directory.departmentHeads(ORG_A)).thenReturn(List.of());
        assertThat(useCase.departmentHeads(admin(ORG_A))).isEmpty();
    }

    @Test
    void createAppRequiresARegisteredCodeAndRefusesDuplicates() {
        when(directory.applications(any())).thenReturn(List.of(new DirectoryApplication("TRAIN", "Train")));
        WalletCommands.AppCreate unknown = new WalletCommands.AppCreate("made-up", "Name", true, true, true);
        assertInvalid(() -> useCase.createApp(admin(PLATFORM), "c", unknown), "not an active application");

        WalletApp train = new WalletApp("TRAIN", "Train", true, true, true, 0);
        when(apps.findByCode("TRAIN")).thenReturn(Optional.of(train));
        WalletCommands.AppCreate dup = new WalletCommands.AppCreate(" train ", "Train", true, true, true);
        assertInvalid(() -> useCase.createApp(admin(PLATFORM), "c", dup), "already has");

        when(apps.findByCode("TRAIN")).thenReturn(Optional.empty());
        when(apps.create(any(), any())).thenReturn(train);
        WalletAppView view = useCase.createApp(admin(PLATFORM), "c", dup);
        assertThat(view).isNotNull();
        assertThat(ports.outboxEvents).hasSize(1);
    }

    @Test
    void updateAppChecksTheStoredVersion() {
        when(apps.update(any(), any())).thenReturn(new WalletApp("MATRIMONY", "New", true, true, true, 4));
        assertThatThrownBy(() -> useCase.updateApp(admin(PLATFORM), "c", "MATRIMONY",
                new WalletCommands.AppUpdate("New", true, true, true, 1))).isInstanceOf(StaleVersionException.class);
        assertThat(useCase.updateApp(admin(PLATFORM), "c", "MATRIMONY",
                new WalletCommands.AppUpdate("New", true, true, true, 3))).isNotNull();
        assertInvalid(() -> useCase.updateApp(admin(PLATFORM), "c", "MATRIMONY",
                new WalletCommands.AppUpdate(" ", true, true, true, 3)), "displayName");
    }

    // ---- links ----

    private AgentLink link(String tenant, LinkStatus status) {
        AgentLink l = new AgentLink(UUID.randomUUID(), tenant, "cust", "agent-old", "MATRIMONY", LinkSource.AGENT_LOAD,
                status, clock.instant(), null, null);
        ports.linksById.put(l.id(), l);
        return l;
    }

    @Test
    void endingALinkAuditsAndNeverTouchesOtherOrganizations() {
        AgentLink l = link(ORG_A, LinkStatus.ACTIVE);
        AgentLinkView view = useCase.updateLink(admin(ORG_A), "c", l.id().toString(),
                new WalletCommands.LinkUpdate("end", null, "left"));
        assertThat(view).isNotNull();
        assertThat(ports.linksById.get(l.id()).status()).isEqualTo(LinkStatus.ENDED);
        // already ended: refused
        assertInvalid(() -> useCase.updateLink(admin(ORG_A), "c", l.id().toString(),
                new WalletCommands.LinkUpdate("END", null, "again")), "ACTIVE");
        AgentLink foreign = link("org-b", LinkStatus.ACTIVE);
        assertThatThrownBy(() -> useCase.updateLink(admin(ORG_A), "c", foreign.id().toString(),
                new WalletCommands.LinkUpdate("END", null, "r"))).isInstanceOf(WalletDomainException.class)
                .hasMessageContaining("not found");
        assertThat(ports.linksById.get(foreign.id()).status()).isEqualTo(LinkStatus.ACTIVE);
    }

    @Test
    void reassigningRequiresAKnownMemberAndAnotherAgent() {
        AgentLink l = link(ORG_A, LinkStatus.ACTIVE);
        String id = l.id().toString();
        assertInvalid(() -> useCase.updateLink(admin(ORG_A), "c", id,
                new WalletCommands.LinkUpdate("DELETE", null, "r")), "REASSIGN or END");
        assertInvalid(() -> useCase.updateLink(admin(ORG_A), "c", id,
                new WalletCommands.LinkUpdate("REASSIGN", null, "r")), "newAgentUserId");
        when(directory.exists("ghost")).thenReturn(false);
        assertInvalid(() -> useCase.updateLink(admin(ORG_A), "c", id,
                new WalletCommands.LinkUpdate("REASSIGN", "ghost", "r")), "not a known user");
        when(directory.exists("outsider")).thenReturn(true);
        when(directory.notInOrganization(ORG_A, List.of("outsider"))).thenReturn(Set.of("outsider"));
        assertInvalid(() -> useCase.updateLink(admin(ORG_A), "c", id,
                new WalletCommands.LinkUpdate("REASSIGN", "outsider", "r")), "not a known user");
        when(directory.exists("agent-old")).thenReturn(true);
        when(directory.notInOrganization(ORG_A, List.of("agent-old"))).thenReturn(Set.of());
        assertInvalid(() -> useCase.updateLink(admin(ORG_A), "c", id,
                new WalletCommands.LinkUpdate("REASSIGN", "agent-old", "r")), "another agent");
    }

    @Test
    void reassigningCreatesANewActiveLinkForTheNewAgent() {
        AgentLink l = link(ORG_A, LinkStatus.ACTIVE);
        when(directory.exists("agent-new")).thenReturn(true);
        when(directory.notInOrganization(ORG_A, List.of("agent-new"))).thenReturn(Set.of());
        AgentLinkView view = useCase.updateLink(admin(ORG_A), "c", l.id().toString(),
                new WalletCommands.LinkUpdate("REASSIGN", "agent-new", "moved"));
        assertThat(view).isNotNull();
        assertThat(ports.links.findActive(ORG_A, "cust")).get().extracting(AgentLink::agentUserId).isEqualTo("agent-new");
    }
}
