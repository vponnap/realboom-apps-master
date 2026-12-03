package com.railcab.franchise.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.railcab.franchise.domain.commission.ProviderFranchiseStore;

/** D9: the driver's own franchise wins over the franchise the caller names; anyone else keeps the caller's choice. */
class PostingFranchiseServiceTest {

    private static final String RIDE = "BESTRIDE_RIDER_APP";

    private final ProviderFranchiseStore store = mock(ProviderFranchiseStore.class);
    private final PostingFranchiseService service = new PostingFranchiseService(store);

    @Test
    void aDriverOfAFranchiseIsSharedUnderTheirOwnFranchise() {
        when(store.activeDriverFranchise("org-a", "driver-1", RIDE)).thenReturn(Optional.of("driver-f"));

        assertThat(service.franchiseOf("org-a", RIDE, "pickup-f", " driver-1 ")).isEqualTo("driver-f");
        assertThat(service.franchiseOf("org-a", RIDE, null, "driver-1")).isEqualTo("driver-f");
        assertThat(service.franchiseOf("org-a", RIDE, "driver-f", "driver-1")).isEqualTo("driver-f");
    }

    @Test
    void aCompanyRunDriverKeepsTheFranchiseTheCallerNamed() {
        when(store.activeDriverFranchise(any(), any(), any())).thenReturn(Optional.empty());

        assertThat(service.franchiseOf("org-a", RIDE, " pickup-f ", "driver-1")).isEqualTo("pickup-f");
        assertThat(service.franchiseOf("org-a", RIDE, " ", "driver-1")).isNull();
    }

    @Test
    void withoutAProviderOrganizationOrVerticalNothingIsLookedUp() {
        assertThat(service.franchiseOf("org-a", RIDE, "pickup-f", null)).isEqualTo("pickup-f");
        assertThat(service.franchiseOf("org-a", RIDE, "pickup-f", " ")).isEqualTo("pickup-f");
        assertThat(service.franchiseOf(null, RIDE, "pickup-f", "driver-1")).isEqualTo("pickup-f");
        assertThat(service.franchiseOf("org-a", " ", null, "driver-1")).isNull();
        verify(store, never()).activeDriverFranchise(any(), any(), any());
    }
}
