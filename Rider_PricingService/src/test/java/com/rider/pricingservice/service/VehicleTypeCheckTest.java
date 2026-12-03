package com.rider.pricingservice.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.railcab.configclient.vehicle.VehicleTypeCatalogue;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

class VehicleTypeCheckTest {

    private final VehicleTypeCatalogue catalogue = mock(VehicleTypeCatalogue.class);

    @Test
    void aCodeInTheCatalogueIsKnownAndOneOutsideItIsNot() {
        when(catalogue.codes(any())).thenReturn(Optional.of(Set.of("BIKE", "SUV_XL")));
        VehicleTypeCheck check = new VehicleTypeCheck(() -> catalogue);

        assertThat(check.isUnknown("SUV_XL")).isFalse();
        assertThat(check.isUnknown("SPACESHIP")).isTrue();
    }

    @Test
    void failsOpenWithoutACatalogueBean() {
        assertThat(VehicleTypeCheck.notChecked().isUnknown("SPACESHIP")).isFalse();
    }

    @Test
    void failsOpenWhenConfigCannotAnswerOrHasNoTypesAtAll() {
        VehicleTypeCheck check = new VehicleTypeCheck(() -> catalogue);
        when(catalogue.codes(any())).thenReturn(Optional.empty());
        assertThat(check.isUnknown("SPACESHIP")).isFalse();

        when(catalogue.codes(any())).thenReturn(Optional.of(Set.of()));
        assertThat(check.isUnknown("SPACESHIP")).isFalse();
    }

    @Test
    void checksAgainAfterConfigComesBack() {
        VehicleTypeCheck check = new VehicleTypeCheck(() -> catalogue);
        when(catalogue.codes(any())).thenReturn(Optional.empty());
        assertThat(check.isUnknown("SPACESHIP")).isFalse();

        when(catalogue.codes(any())).thenReturn(Optional.of(Set.of("BIKE")));
        assertThat(check.isUnknown("SPACESHIP")).isTrue();
    }
}
