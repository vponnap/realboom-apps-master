package com.rider.onboardingservice.vehicletype;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.onboardingservice.vehicletype.application.VehicleTypeOptionsService;
import com.rider.onboardingservice.vehicletype.config.VehicleTypeOptionsConfig;
import com.rider.onboardingservice.vehicletype.config.VehicleTypeOptionsProperties;
import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Clock;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/** Properties defaults and the wiring of the lookup on and off. */
class VehicleTypeOptionsConfigTest {

    private static final String DISCOVERY = "http://REALBOOM-CONFIGSERVICE/api/v1/config";

    @Test
    void missingOrNonPositiveDurationsFallBackToTheDefaults() {
        VehicleTypeOptionsProperties p = new VehicleTypeOptionsProperties(true, "", DISCOVERY, null, Duration.ZERO);

        assertThat(p.cacheTtl()).isEqualTo(VehicleTypeOptionsProperties.DEFAULT_CACHE_TTL);
        assertThat(p.callTimeout()).isEqualTo(VehicleTypeOptionsProperties.DEFAULT_CALL_TIMEOUT);
        assertThat(new VehicleTypeOptionsProperties(true, "", DISCOVERY, Duration.ofSeconds(-1), null).cacheTtl())
                .isEqualTo(VehicleTypeOptionsProperties.DEFAULT_CACHE_TTL);
    }

    @Test
    void anExplicitUrlWinsOverDiscovery() {
        VehicleTypeOptionsProperties explicit = new VehicleTypeOptionsProperties(true, " http://config:9102 ", DISCOVERY,
                Duration.ofSeconds(30), Duration.ofSeconds(2));
        VehicleTypeOptionsProperties discovered = new VehicleTypeOptionsProperties(true, null, DISCOVERY,
                Duration.ofSeconds(30), Duration.ofSeconds(2));

        assertThat(explicit.viaDiscovery()).isFalse();
        assertThat(explicit.apiRoot()).isEqualTo("http://config:9102/api/v1/config");
        assertThat(discovered.viaDiscovery()).isTrue();
        assertThat(discovered.apiRoot()).isEqualTo(DISCOVERY);
    }

    @Test
    void theServiceIsWiredWithTheCatalogueOnlyWhenEnabled() {
        VehicleTypeOptionsConfig config = new VehicleTypeOptionsConfig();
        Clock clock = Clock.systemUTC();

        VehicleTypeOptionsService on = config.vehicleTypeOptionsService(new VehicleTypeOptionsProperties(true, "", DISCOVERY,
                Duration.ofSeconds(60), Duration.ofSeconds(3)), WebClient.builder(), "token", new ObjectMapper(), clock);
        VehicleTypeOptionsService explicit = config.vehicleTypeOptionsService(new VehicleTypeOptionsProperties(true,
                "http://config:9102", DISCOVERY, Duration.ofSeconds(60), Duration.ofSeconds(3)), WebClient.builder(), "token",
                new ObjectMapper(), clock);
        VehicleTypeOptionsService off = config.vehicleTypeOptionsService(new VehicleTypeOptionsProperties(false, "", DISCOVERY,
                Duration.ofSeconds(60), Duration.ofSeconds(3)), WebClient.builder(), "token", new ObjectMapper(), clock);

        assertThat(on.enabled()).isTrue();
        assertThat(explicit.enabled()).isTrue();
        assertThat(off.enabled()).isFalse();
    }
}
