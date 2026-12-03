package com.rider.locationservice.maps.place;

import com.rider.locationservice.maps.GoogleMapsProperties;
import com.rider.locationservice.maps.MapsConstants;
import com.rider.locationservice.maps.MapsProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * Resolves the active {@link PlaceProvider} from {@code rider.maps.place-provider} (default "photon"), the same way
 * {@code RouteProviderConfig} does for routing: every provider names itself with {@link PlaceProvider#key()}, so adding a
 * backend needs no change here. An unknown name fails the start-up with the list of available ones. (Providers are matched
 * by key, not by bean name, because the route providers already use the bean name "google".)
 */
@Configuration
@Slf4j
public class PlaceProviderConfig {

    @Bean
    public PlaceProvider activePlaceProvider(MapsProperties mapsProperties, GoogleMapsProperties googleProperties,
                                             List<PlaceProvider> providers) {
        String configured = mapsProperties.getPlaceProvider();
        String key = configured == null ? "" : configured.trim().toLowerCase();
        PlaceProvider provider = providers.stream().filter(candidate -> candidate.key().equals(key)).findFirst().orElse(null);
        if (provider == null) {
            throw new IllegalStateException(
                    "Unknown rider.maps.place-provider '" + configured + "'. Available providers: "
                            + providers.stream().map(PlaceProvider::key).toList());
        }
        if (MapsConstants.PROVIDER_GOOGLE.equals(key)
                && (googleProperties.getApiKey() == null || googleProperties.getApiKey().isBlank())) {
            log.warn("Place provider 'google' is selected but rider.maps.google.api-key is empty; searches will use Photon");
        }
        log.info("Place provider selected: {}", key);
        return provider;
    }
}
