package com.rider.onboardingservice.vehicletype;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.resilient.ResilienceProfile;
import com.railcab.resilient.ResilientCaller;
import com.rider.onboardingservice.vehicletype.adapter.out.ConfigVehicleTypeCatalog;
import com.rider.onboardingservice.vehicletype.application.UnknownCityException;
import com.rider.onboardingservice.vehicletype.application.VehicleTypeCatalogUnavailableException;
import com.rider.onboardingservice.vehicletype.domain.VehicleTypeOption;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The Config adapter: what it sends, which entries it keeps, and how Config's failures are reported. No network. */
class ConfigVehicleTypeCatalogTest {

    private static final String BODY = """
            {"responseObject":[
              {"code":"bike","name":"Bike","passengerCapacity":1,"active":true,"availableInCity":false},
              {"code":"AUTO","name":"","passengerCapacity":3,"active":true,"availableInCity":true},
              {"code":"CAB_XL","name":"Cab XL","passengerCapacity":6,"active":false,"availableInCity":true},
              {"code":"","name":"blank","active":true},
              {"name":"no code","active":true},
              {"code":"SCOOTY","name":"Scooty","active":true}
            ]}""";

    private final AtomicReference<ClientRequest> sent = new AtomicReference<>();

    private ConfigVehicleTypeCatalog catalog(HttpStatus status, String body) {
        WebClient webClient = WebClient.builder()
                .baseUrl("http://config/api/v1/config")
                .exchangeFunction(request -> {
                    sent.set(request);
                    return Mono.just(ClientResponse.create(status)
                            .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                            .body(body).build());
                })
                .build();
        ResilientCaller caller = new ResilientCaller("config-test",
                ResilienceProfile.defaults().withCallTimeout(Duration.ofSeconds(2)).withMaxAttempts(1));
        return new ConfigVehicleTypeCatalog(webClient, caller, "svc-token", new ObjectMapper());
    }

    @Test
    void withoutACityTheTypesOnByDefaultAreKeptInConfigsOrderWithTheServiceTokenAndOrganization() {
        List<VehicleTypeOption> options = catalog(HttpStatus.OK, BODY).available("org-a", null);

        assertThat(options).containsExactly(
                new VehicleTypeOption("BIKE", "Bike", 1),
                new VehicleTypeOption("AUTO", "AUTO", 3),
                new VehicleTypeOption("SCOOTY", "Scooty", 0));
        ClientRequest request = sent.get();
        assertThat(request.url().getPath()).isEqualTo("/api/v1/config/internal/vehicle-types");
        assertThat(request.url().getQuery()).isNull();
        assertThat(request.headers().getFirst("X-Rider-Service-Token")).isEqualTo("svc-token");
        assertThat(request.headers().getFirst("X-Tenant-Id")).isEqualTo("org-a");
    }

    @Test
    void withACityTheTypesSwitchedOnThereAreKeptAndNoOrganizationMeansNoTenantHeader() {
        List<VehicleTypeOption> options = catalog(HttpStatus.OK, BODY).available(null, "BLR");

        assertThat(options).extracting(VehicleTypeOption::code).containsExactly("AUTO", "CAB_XL");
        assertThat(sent.get().url().getQuery()).isEqualTo("cityCode=BLR");
        assertThat(sent.get().headers().containsKey("X-Tenant-Id")).isFalse();
    }

    @Test
    void anUnknownCityIsReportedAsSuch() {
        assertThatThrownBy(() -> catalog(HttpStatus.NOT_FOUND, "{}").available("org-a", "ZZZ"))
                .isInstanceOf(UnknownCityException.class);
    }

    @Test
    void aServerErrorARefusalOrANonListReplyMeansTheCatalogueIsUnavailable() {
        assertThatThrownBy(() -> catalog(HttpStatus.INTERNAL_SERVER_ERROR, "{}").available("org-a", null))
                .isInstanceOf(VehicleTypeCatalogUnavailableException.class);
        assertThatThrownBy(() -> catalog(HttpStatus.NOT_FOUND, "{}").available("org-a", null))
                .isInstanceOf(VehicleTypeCatalogUnavailableException.class);
        assertThatThrownBy(() -> catalog(HttpStatus.UNAUTHORIZED, "{}").available("org-a", null))
                .isInstanceOf(VehicleTypeCatalogUnavailableException.class);
        assertThatThrownBy(() -> catalog(HttpStatus.OK, "{\"responseObject\":{}}").available("org-a", null))
                .isInstanceOf(VehicleTypeCatalogUnavailableException.class);
        assertThatThrownBy(() -> catalog(HttpStatus.OK, "not json").available("org-a", null))
                .isInstanceOf(VehicleTypeCatalogUnavailableException.class);
    }

    @Test
    void anEmptyListFromConfigIsARealAnswer() {
        assertThat(catalog(HttpStatus.OK, "{\"responseObject\":[]}").available("org-a", null)).isEmpty();
    }
}
