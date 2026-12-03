package com.railcab.wallet.application;

import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import com.railcab.wallet.domain.model.WalletApp;
import com.railcab.wallet.domain.port.WalletAppRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** An unknown code is registered from UAM once, only outside a transaction; otherwise it is refused as before. */
class AppPolicyLazyRegistrationTest {

    private static final WalletApp TRAIN = new WalletApp("TRAIN", "Train", true, true, true, 0);

    private WalletAppRepository apps;
    private WalletAppRegistrar registrar;
    private AppPolicy policy;

    @BeforeEach
    void setUp() {
        apps = mock(WalletAppRepository.class);
        registrar = mock(WalletAppRegistrar.class);
        policy = new AppPolicy(apps, registrar);
    }

    @AfterEach
    void clearTransaction() {
        TransactionSynchronizationManager.setActualTransactionActive(false);
    }

    @Test
    void anUnknownCodeListedByUamIsRegisteredAndAccepted() {
        when(apps.findByCode("TRAIN")).thenReturn(Optional.empty(), Optional.of(TRAIN));
        when(registrar.registerOne("TRAIN")).thenReturn(true);

        assertThat(policy.requireConsumer("TRAIN")).isEqualTo(TRAIN);
    }

    @Test
    void anUnknownCodeUamDoesNotListStaysRefused() {
        when(apps.findByCode("MADE_UP")).thenReturn(Optional.empty());
        when(registrar.registerOne("MADE_UP")).thenReturn(false);

        assertThatThrownBy(() -> policy.requireIssuer("MADE_UP")).isInstanceOf(WalletDomainException.class)
                .extracting(e -> ((WalletDomainException) e).errorCode()).isEqualTo(WalletErrorCode.APP_NOT_ENABLED);
    }

    @Test
    void aKnownCodeNeverCallsTheRegistrar() {
        when(apps.findByCode("TRAIN")).thenReturn(Optional.of(TRAIN));

        policy.requireEnabled("TRAIN");

        verify(registrar, never()).registerOne("TRAIN");
    }

    @Test
    void noUamCallIsMadeWhileATransactionIsOpen() {
        when(apps.findByCode("TRAIN")).thenReturn(Optional.empty());
        TransactionSynchronizationManager.setActualTransactionActive(true);

        assertThatThrownBy(() -> policy.requireEnabled("TRAIN")).isInstanceOf(WalletDomainException.class);

        verify(registrar, never()).registerOne("TRAIN");
    }

    @Test
    void requireKnownNeverRegisters() {
        when(apps.findByCode("TRAIN")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> policy.requireKnown("TRAIN")).isInstanceOf(WalletDomainException.class);

        verify(registrar, never()).registerOne("TRAIN");
    }

    @Test
    void aRegisteredButDisabledAppIsStillRefused() {
        when(apps.findByCode("TRAIN")).thenReturn(Optional.empty(), Optional.of(new WalletApp("TRAIN", "Train", false, true, true, 0)));
        when(registrar.registerOne("TRAIN")).thenReturn(true);

        assertThatThrownBy(() -> policy.requireEnabled("TRAIN")).isInstanceOf(WalletDomainException.class);
    }
}
