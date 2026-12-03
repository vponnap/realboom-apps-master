package com.railcab.wallet.application;

import com.railcab.wallet.MutableClock;
import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.model.DirectoryApplication;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** A UAM application gets a wallet configuration only if UAM knows it and it has none yet. */
class WalletAppCreationTest {

    private static final String PLATFORM = "default";

    private final MutableClock clock = new MutableClock(Instant.parse("2026-10-01T08:00:00Z"));
    private final InMemoryLedgerPorts ports = new InMemoryLedgerPorts();
    private WalletAppRepository apps;
    private UserDirectory directory;
    private AdminSettingsUseCase settings;
    private final CallerIdentity platformAdmin = new CallerIdentity("admin-1", "ADMIN", List.of("ADMIN"), null, PLATFORM, false);

    @BeforeEach
    void setUp() {
        PlatformTransactionManager tm = mock(PlatformTransactionManager.class);
        apps = mock(WalletAppRepository.class);
        directory = mock(UserDirectory.class);
        when(directory.applications(any())).thenReturn(List.of(new DirectoryApplication("MATRIMONY", "Matrimony"),
                new DirectoryApplication("TRAIN", "Train Booking")));
        when(apps.findAll()).thenReturn(List.of(new WalletApp("MATRIMONY", "Matrimony", true, true, true, 0)));
        when(apps.findByCode("MATRIMONY")).thenReturn(Optional.of(new WalletApp("MATRIMONY", "Matrimony", true, true, true, 0)));
        when(apps.findByCode("TRAIN")).thenReturn(Optional.empty());
        when(apps.create(any(), any())).thenAnswer(i -> i.getArgument(0));
        WalletSettings walletSettings = new WalletSettings(Money.of("1"), Money.of("1"), Money.of("1"),
                Duration.ofHours(1), Duration.ofHours(1), false, PLATFORM, 10, 10, 3, 10, Duration.ofSeconds(30));
        settings = new AdminSettingsUseCase(ports.accounts, apps, ports.links, directory, mock(AppPolicy.class),
                new AdminAuditRecorder(ports.outbox, clock), walletSettings, clock, tm, ports.floatTerms);
    }

    @Test
    void onlyApplicationsWithoutAConfigurationAreOffered() {
        assertThat(settings.availableApps(platformAdmin)).extracting(DirectoryApplication::code).containsExactly("TRAIN");
    }

    @Test
    void aRegisteredApplicationGetsItsConfiguration() {
        var created = settings.createApp(platformAdmin, "c-1", new WalletCommands.AppCreate("train", "Train Booking", true, true, false));

        assertThat(created.appCode()).isEqualTo("TRAIN");
        assertThat(created.canIssue()).isTrue();
        assertThat(created.canConsume()).isFalse();
        verify(apps).create(any(), any());
    }

    @Test
    void creatingAnAppProvisionsItsSystemAccountsInTheAdminsOrganization() {
        settings.createApp(platformAdmin, "c-1", new WalletCommands.AppCreate("train", "Train Booking", true, true, false));

        var key = com.railcab.wallet.domain.model.AccountKey.system(PLATFORM, com.railcab.wallet.domain.model.AccountType.SYS_APP_REVENUE, "TRAIN");
        assertThat(ports.accounts.find(key)).isPresent();
    }

    @Test
    void anApplicationUamDoesNotKnowIsRefused() {
        assertThatThrownBy(() -> settings.createApp(platformAdmin, "c-1", new WalletCommands.AppCreate("MADE_UP", "Made up", true, true, true)))
                .isInstanceOf(WalletDomainException.class);
        verify(apps, never()).create(any(), any());
    }

    @Test
    void anAlreadyConfiguredApplicationIsRefused() {
        assertThatThrownBy(() -> settings.createApp(platformAdmin, "c-1", new WalletCommands.AppCreate("MATRIMONY", "Matrimony", true, true, true)))
                .isInstanceOf(WalletDomainException.class);
        verify(apps, never()).create(any(), any());
    }

    @Test
    void anOrganizationAdminCannotConfigureApps() {
        CallerIdentity orgAdmin = new CallerIdentity("admin-2", "ADMIN", List.of("ADMIN"), null, "org-a", false);

        assertThatThrownBy(() -> settings.createApp(orgAdmin, "c-1", new WalletCommands.AppCreate("TRAIN", "Train", true, true, true)))
                .isInstanceOf(WalletDomainException.class);
    }

    @Test
    void theAdminSeesTheHeadsOfTheirOrganizationsDepartments() {
        var head = new com.railcab.wallet.domain.model.DepartmentHead("u-1", "TECH", "Technology", "user-asha", "Asha");
        when(directory.departmentHeads(PLATFORM)).thenReturn(List.of(head));

        assertThat(settings.departmentHeads(platformAdmin)).containsExactly(head);
    }
}
