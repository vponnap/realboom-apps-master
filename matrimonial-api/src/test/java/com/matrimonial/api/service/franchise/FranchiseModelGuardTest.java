package com.matrimonial.api.service.franchise;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.matrimonial.api.config.FranchiseMatrimonyProperties;
import com.matrimonial.api.exception.FranchiseModelNotInUseException;
import com.matrimonial.api.service.identity.OperatingModelClient;
import com.railcab.resilient.DownstreamUnavailableException;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** A proposal starts only while the organization runs through franchises (FRANCHISE or HYBRID), once the check is switched on. */
class FranchiseModelGuardTest {

    private OperatingModelClient models;
    private FranchiseMatrimonyProperties properties;
    private FranchiseModelGuard guard;

    @BeforeEach
    void setUp() {
        models = mock(OperatingModelClient.class);
        properties = new FranchiseMatrimonyProperties();
        properties.setOperatingModelCheck(true);
        guard = new FranchiseModelGuard(models, properties);
    }

    @Test
    void aFranchiseOrganizationMayStartProposals() {
        when(models.modelOf("org-a")).thenReturn(Optional.of("franchise"));

        assertThatCode(() -> guard.requireFranchiseModel("org-a")).doesNotThrowAnyException();
    }

    @Test
    void aHybridOrganizationMayStartProposalsLikeAFranchiseOne() {
        when(models.modelOf("org-h")).thenReturn(Optional.of("HYBRID"));
        when(models.modelOf("org-l")).thenReturn(Optional.of("hybrid"));

        assertThatCode(() -> guard.requireFranchiseModel("org-h")).doesNotThrowAnyException();
        assertThatCode(() -> guard.requireFranchiseModel("org-l")).doesNotThrowAnyException();
    }

    @Test
    void aDirectOrUnknownOrganizationMayNot() {
        when(models.modelOf("org-d")).thenReturn(Optional.of("DIRECT"));
        when(models.modelOf("org-x")).thenReturn(Optional.empty());
        when(models.modelOf("org-p")).thenReturn(Optional.of("PARTNER"));

        assertThatThrownBy(() -> guard.requireFranchiseModel("org-d")).isInstanceOf(FranchiseModelNotInUseException.class);
        assertThatThrownBy(() -> guard.requireFranchiseModel("org-x")).isInstanceOf(FranchiseModelNotInUseException.class);
        assertThatThrownBy(() -> guard.requireFranchiseModel("org-p")).isInstanceOf(FranchiseModelNotInUseException.class);
    }

    @Test
    void aUamOutageRefusesRatherThanGuesses() {
        when(models.modelOf(any())).thenThrow(new DownstreamUnavailableException("uam-operating-model",
                DownstreamUnavailableException.Reason.TIMEOUT, null));

        assertThatThrownBy(() -> guard.requireFranchiseModel("org-a")).isInstanceOf(DownstreamUnavailableException.class);
    }

    @Test
    void offByDefaultNothingIsAsked() {
        FranchiseModelGuard byDefault = new FranchiseModelGuard(models, new FranchiseMatrimonyProperties());

        assertThatCode(() -> byDefault.requireFranchiseModel("org-d")).doesNotThrowAnyException();
        verify(models, never()).modelOf(any());
    }
}
