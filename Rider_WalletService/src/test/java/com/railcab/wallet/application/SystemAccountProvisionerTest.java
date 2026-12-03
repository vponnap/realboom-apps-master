package com.railcab.wallet.application;

import com.railcab.wallet.domain.model.AccountKey;
import com.railcab.wallet.domain.model.AccountType;
import com.railcab.wallet.domain.model.WalletApp;
import com.railcab.wallet.domain.port.WalletAppRepository;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SystemAccountProvisionerTest {

    private final InMemoryLedgerPorts ports = new InMemoryLedgerPorts();
    private final WalletAppRepository apps = mock(WalletAppRepository.class);
    private final SystemAccountProvisioner provisioner = new SystemAccountProvisioner(ports.accounts, apps,
            Clock.fixed(Instant.parse("2026-11-09T12:00:00Z"), ZoneOffset.UTC));

    @Test
    void anOrganizationGetsTheSystemAccountsOfEveryConfiguredAppAndOnlyItsOwn() {
        when(apps.findAll()).thenReturn(List.of(new WalletApp("TRAIN", "Train", true, true, true, 0),
                new WalletApp("MATRIMONY", "Matrimony", true, true, true, 0)));

        provisioner.ensureForTenant("org-a");
        provisioner.ensureForTenant("org-a");

        assertThat(ports.accounts.find(AccountKey.system("org-a", AccountType.SYS_APP_REVENUE, "TRAIN"))).isPresent();
        assertThat(ports.accounts.find(AccountKey.system("org-a", AccountType.SYS_ISSUANCE, "MATRIMONY"))).isPresent();
        assertThat(ports.accounts.find(AccountKey.system("org-b", AccountType.SYS_APP_REVENUE, "TRAIN"))).isEmpty();
    }
}
