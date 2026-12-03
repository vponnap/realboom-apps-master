package com.rider.locationservice.maps.route;

import com.rider.locationservice.maps.MapsProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Map;

/**
 * Resolves the active {@link RouteProvider} from {@code rider.maps.route-provider}
 * (default "osrm"). Spring populates {@code providersByName} with every
 * {@link RouteProvider} bean keyed by its bean name — since each provider is
 * registered as {@code @Component("<key>")}, that name is exactly the config
 * value we match against. Adding a new backend needs no change here: just
 * add a new {@code @Component("<key>")} implementing {@link RouteProvider}.
 */
@Configuration
@Slf4j
public class RouteProviderConfig {

    @Bean
    public RouteProvider activeRouteProvider(MapsProperties mapsProperties, Map<String, RouteProvider> providersByName) {
        String configured = mapsProperties.getRouteProvider();
        String key = configured == null ? "" : configured.trim().toLowerCase();
        RouteProvider provider = providersByName.get(key);
        if (provider == null) {
            throw new IllegalStateException(
                    "Unknown rider.maps.route-provider '" + configured + "'. Available providers: "
                            + providersByName.keySet());
        }
        log.info("Route provider selected: {}", key);
        return provider;
    }
}
