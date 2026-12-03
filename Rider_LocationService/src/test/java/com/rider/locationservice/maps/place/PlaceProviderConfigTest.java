package com.rider.locationservice.maps.place;

import com.rider.locationservice.maps.GoogleMapsProperties;
import com.rider.locationservice.maps.MapsProperties;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Which place provider a profile gets: the one named in rider.maps.place-provider, or a start-up failure. */
class PlaceProviderConfigTest {

    private final PlaceProvider photon = named("photon");
    private final PlaceProvider google = named("google");
    private final List<PlaceProvider> providers = List.of(photon, google);
    private final PlaceProviderConfig config = new PlaceProviderConfig();

    private static PlaceProvider named(String key) {
        PlaceProvider provider = mock(PlaceProvider.class);
        when(provider.key()).thenReturn(key);
        return provider;
    }

    private MapsProperties maps(String provider) {
        MapsProperties maps = new MapsProperties();
        maps.setPlaceProvider(provider);
        return maps;
    }

    @Test
    void photonIsTheDefault() {
        assertThat(config.activePlaceProvider(new MapsProperties(), new GoogleMapsProperties(), providers)).isSameAs(photon);
    }

    @Test
    void theNamedProviderIsChosenIgnoringCaseAndSpaces() {
        assertThat(config.activePlaceProvider(maps(" Google "), new GoogleMapsProperties(), providers)).isSameAs(google);
    }

    @Test
    void googleWithoutAKeyIsStillChosenSoPhotonCanAnswerThroughIt() {
        GoogleMapsProperties noKey = new GoogleMapsProperties();
        noKey.setApiKey(null);

        assertThat(config.activePlaceProvider(maps("google"), noKey, providers)).isSameAs(google);
    }

    @Test
    void anUnknownProviderStopsTheStartUpAndListsTheAvailableOnes() {
        assertThatThrownBy(() -> config.activePlaceProvider(maps("mapbox"), new GoogleMapsProperties(), providers))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Unknown rider.maps.place-provider 'mapbox'")
                .hasMessageContaining("photon")
                .hasMessageContaining("google");
    }

    @Test
    void aMissingProviderNameStopsTheStartUpToo() {
        assertThatThrownBy(() -> config.activePlaceProvider(maps(null), new GoogleMapsProperties(), providers))
                .isInstanceOf(IllegalStateException.class);
    }
}
