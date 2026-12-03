package com.railcab.wallet.application;

import com.railcab.wallet.MutableClock;
import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import com.railcab.wallet.domain.model.DirectoryApplication;
import com.railcab.wallet.domain.model.Money;
import com.railcab.wallet.domain.model.WalletApp;
import com.railcab.wallet.domain.port.SchedulerLock;
import com.railcab.wallet.domain.port.UserDirectory;
import com.railcab.wallet.domain.port.WalletAppRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** UAM applications become wallet apps by themselves; existing rows are never touched and a UAM outage is harmless. */
class WalletAppRegistrarTest {

    private static final String PLATFORM = "default";

    private final MutableClock clock = new MutableClock(Instant.parse("2026-10-01T08:00:00Z"));
    private WalletAppRepository apps;
    private UserDirectory directory;
    private SchedulerLock lock;
    private WalletAppRegistrar registrar;
    private final com.railcab.wallet.domain.port.AccountRepository accounts = mock(com.railcab.wallet.domain.port.AccountRepository.class);

    @BeforeEach
    void setUp() {
        apps = mock(WalletAppRepository.class);
        directory = mock(UserDirectory.class);
        lock = mock(SchedulerLock.class);
        when(lock.tryAcquire(anyString(), anyLong())).thenReturn(true);
        when(apps.createIfAbsent(any(), any())).thenReturn(true);
        registrar = registrar(AppRegistrationPolicy.defaults());
    }

    private WalletAppRegistrar registrar(AppRegistrationPolicy policy) {
        WalletSettings settings = new WalletSettings(Money.of("1"), Money.of("1"), Money.of("1"), Duration.ofHours(1),
                Duration.ofHours(1), false, PLATFORM, 10, 10, 3, 10, Duration.ofSeconds(30));
        return new WalletAppRegistrar(apps, directory, lock, settings, policy, clock, accounts,
                org.mockito.Mockito.mock(org.springframework.transaction.PlatformTransactionManager.class));
    }

    @Test
    void aNewAppGetsItsSystemAccountsAndExistingAppsAreBackfilled() {
        when(directory.applications(PLATFORM)).thenReturn(List.of(new DirectoryApplication("TRAIN", "Train")));
        when(apps.findAll()).thenReturn(List.of(new WalletApp("OLD", "Old", true, true, true, 0)));

        registrar.registerMissing();

        long perApp = java.util.Arrays.stream(com.railcab.wallet.domain.model.AccountType.values())
                .filter(t -> t.ownerType() == com.railcab.wallet.domain.model.OwnerType.SYSTEM && t.perApp()).count();
        ArgumentCaptor<com.railcab.wallet.domain.model.AccountKey> keys = ArgumentCaptor.forClass(com.railcab.wallet.domain.model.AccountKey.class);
        verify(accounts, times((int) perApp * 2)).ensure(keys.capture(), any());
        assertThat(keys.getAllValues()).extracting(com.railcab.wallet.domain.model.AccountKey::appCode).contains("TRAIN", "OLD");
        assertThat(keys.getAllValues()).extracting(com.railcab.wallet.domain.model.AccountKey::tenantId).containsOnly(PLATFORM);
    }

    @Test
    void missingAppsAreCreatedWithTheDefaultsAndTheUamName() {
        when(directory.applications(PLATFORM)).thenReturn(List.of(new DirectoryApplication("train", "Train Booking"),
                new DirectoryApplication("FOOD", " ")));
        when(apps.findAll()).thenReturn(List.of());

        assertThat(registrar.registerMissing()).isEqualTo(2);

        ArgumentCaptor<WalletApp> created = ArgumentCaptor.forClass(WalletApp.class);
        verify(apps, times(2)).createIfAbsent(created.capture(), any());
        assertThat(created.getAllValues()).extracting(WalletApp::appCode).containsExactly("TRAIN", "FOOD");
        assertThat(created.getAllValues()).extracting(WalletApp::displayName).containsExactly("Train Booking", "FOOD");
        assertThat(created.getAllValues()).allSatisfy(a -> {
            assertThat(a.enabled()).isTrue();
            assertThat(a.canIssue()).isTrue();
            assertThat(a.canConsume()).isTrue();
        });
    }

    @Test
    void configuredDefaultsCanRegisterNewAppsSwitchedOff() {
        registrar = registrar(new AppRegistrationPolicy(true, false, false, false, 50, Duration.ofMinutes(1)));
        when(directory.applications(PLATFORM)).thenReturn(List.of(new DirectoryApplication("TRAIN", "Train")));
        when(apps.findAll()).thenReturn(List.of());

        registrar.registerMissing();

        ArgumentCaptor<WalletApp> created = ArgumentCaptor.forClass(WalletApp.class);
        verify(apps).createIfAbsent(created.capture(), any());
        assertThat(created.getValue().enabled()).isFalse();
        assertThat(created.getValue().canIssue()).isFalse();
        assertThat(created.getValue().canConsume()).isFalse();
    }

    @Test
    void existingRowsEvenSwitchedOffAreNeverTouched() {
        when(directory.applications(PLATFORM)).thenReturn(List.of(new DirectoryApplication("MATRIMONY", "Matrimony 2")));
        when(apps.findAll()).thenReturn(List.of(new WalletApp("MATRIMONY", "Matrimony", false, false, false, 3)));

        assertThat(registrar.registerMissing()).isZero();

        verify(apps, never()).createIfAbsent(any(), any());
        verify(apps, never()).update(any(), any());
    }

    @Test
    void aCreationRaceWithAnotherInstanceIsIgnored() {
        when(directory.applications(PLATFORM)).thenReturn(List.of(new DirectoryApplication("TRAIN", "Train")));
        when(apps.findAll()).thenReturn(List.of());
        when(apps.createIfAbsent(any(), any())).thenReturn(false);

        assertThat(registrar.registerMissing()).isZero();
    }

    @Test
    void aFailingInsertDoesNotStopTheOtherApps() {
        when(directory.applications(PLATFORM)).thenReturn(List.of(new DirectoryApplication("A", "A"),
                new DirectoryApplication("B", "B")));
        when(apps.findAll()).thenReturn(List.of());
        when(apps.createIfAbsent(any(), any())).thenThrow(new IllegalStateException("db")).thenReturn(true);

        assertThat(registrar.registerMissing()).isEqualTo(1);
    }

    @Test
    void aUamOutageSkipsTheRoundWithoutFailing() {
        when(directory.applications(PLATFORM)).thenThrow(
                new WalletDomainException(WalletErrorCode.DOWNSTREAM_UNAVAILABLE, "uam down"));

        assertThat(registrar.registerMissing()).isZero();

        verify(apps, never()).createIfAbsent(any(), any());
    }

    @Test
    void oneRoundCreatesAtMostTheConfiguredNumber() {
        registrar = registrar(new AppRegistrationPolicy(true, true, true, true, 1, Duration.ofMinutes(1)));
        when(directory.applications(PLATFORM)).thenReturn(List.of(new DirectoryApplication("A", "A"),
                new DirectoryApplication("B", "B")));
        when(apps.findAll()).thenReturn(List.of());

        assertThat(registrar.registerMissing()).isEqualTo(1);
    }

    @Test
    void aCodeLongerThanTheColumnIsSkipped() {
        when(directory.applications(PLATFORM)).thenReturn(List.of(new DirectoryApplication("X".repeat(33), "Too long")));
        when(apps.findAll()).thenReturn(List.of());

        assertThat(registrar.registerMissing()).isZero();
    }

    @Test
    void disabledRegistersNothingAndAsksNobody() {
        registrar = registrar(AppRegistrationPolicy.off());

        assertThat(registrar.runScheduled()).isZero();
        assertThat(registrar.registerMissing()).isZero();
        assertThat(registrar.registerOne("TRAIN")).isFalse();

        verify(directory, never()).applications(any());
    }

    @Test
    void scheduledRunDoesNothingWhenAnotherInstanceHoldsTheLease() {
        when(lock.tryAcquire(WalletApplicationConstants.LOCK_APP_REGISTRATION, 30_000L)).thenReturn(false);

        assertThat(registrar.runScheduled()).isZero();

        verify(directory, never()).applications(any());
        verify(lock, never()).release(anyString());
    }

    @Test
    void scheduledRunReleasesTheLeaseEvenWhenItFails() {
        when(directory.applications(PLATFORM)).thenReturn(List.of(new DirectoryApplication("TRAIN", "Train")));
        when(apps.findAll()).thenThrow(new IllegalStateException("db"));

        assertThatThrownBy(() -> registrar.runScheduled()).isInstanceOf(IllegalStateException.class);

        verify(lock).release(WalletApplicationConstants.LOCK_APP_REGISTRATION);
    }

    @Test
    void scheduledRunCreatesMissingApps() {
        when(directory.applications(PLATFORM)).thenReturn(List.of(new DirectoryApplication("TRAIN", "Train")));
        when(apps.findAll()).thenReturn(List.of());

        assertThat(registrar.runScheduled()).isEqualTo(1);

        verify(lock).release(WalletApplicationConstants.LOCK_APP_REGISTRATION);
    }

    @Test
    void registerOneRegistersAListedCodeOnly() {
        when(directory.applications(PLATFORM)).thenReturn(List.of(new DirectoryApplication("TRAIN", "Train")));
        when(apps.findByCode("TRAIN")).thenReturn(Optional.empty(), Optional.of(new WalletApp("TRAIN", "Train", true, true, true, 0)));
        when(apps.findByCode("MADE_UP")).thenReturn(Optional.empty());

        assertThat(registrar.registerOne("TRAIN")).isTrue();
        assertThat(registrar.registerOne("MADE_UP")).isFalse();
        verify(apps, times(1)).createIfAbsent(any(), any());
    }

    @Test
    void registerOneAnswersTrueForAnExistingRowWithoutAskingUam() {
        when(apps.findByCode("TRAIN")).thenReturn(Optional.of(new WalletApp("TRAIN", "Train", false, false, false, 1)));

        assertThat(registrar.registerOne("TRAIN")).isTrue();

        verify(directory, never()).applications(any());
    }

    @Test
    void anUnlistedCodeIsNotAskedAboutAgainUntilTheMissCacheExpires() {
        when(directory.applications(PLATFORM)).thenReturn(List.of());
        when(apps.findByCode("MADE_UP")).thenReturn(Optional.empty());

        assertThat(registrar.registerOne("MADE_UP")).isFalse();
        assertThat(registrar.registerOne("MADE_UP")).isFalse();
        verify(directory, times(1)).applications(PLATFORM);

        clock.advance(Duration.ofMinutes(2));
        assertThat(registrar.registerOne("MADE_UP")).isFalse();
        verify(directory, times(2)).applications(PLATFORM);
    }

    @Test
    void registerOneRefusesALowerCaseCodeAndSurvivesAnOutage() {
        assertThat(registrar.registerOne("train")).isFalse();
        assertThat(registrar.registerOne(null)).isFalse();

        when(directory.applications(PLATFORM)).thenThrow(
                new WalletDomainException(WalletErrorCode.DOWNSTREAM_UNAVAILABLE, "uam down"));
        when(apps.findByCode("TRAIN")).thenReturn(Optional.empty());
        assertThat(registrar.registerOne("TRAIN")).isFalse();
    }
}
