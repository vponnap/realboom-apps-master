package com.rider.onboardingservice.integration.provisioning;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.net.URI;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

/**
 * The customer/dispatch base URLs end at "/api", and both services mount their controllers under
 * "/api/v1/...". A request to a bare "/customers" or "/drivers" reaches no controller (the
 * "No static resource api/drivers" failure seen in production), so the full versioned path is pinned here.
 */
class UserProvisioningClientPathTest {

    private static WebClient capturing(String baseUrl, AtomicReference<URI> seen) {
        return WebClient.builder()
                .baseUrl(baseUrl)
                .exchangeFunction(request -> {
                    seen.set(request.url());
                    return Mono.just(ClientResponse.create(HttpStatus.OK).build());
                })
                .build();
    }

    @Test
    void customerProfileIsPostedToTheVersionedCustomersPath() {
        AtomicReference<URI> seen = new AtomicReference<>();
        UserProvisioningClient client = new UserProvisioningClient(
                mock(WebClient.class), capturing("http://customer:9016/api", seen), mock(WebClient.class));

        client.createCustomerProfile("user-1", "Asha", "9876543210", "asha@example.com", "Mumbai");

        assertEquals("http://customer:9016/api/v1/internal/customers", seen.get().toString());
    }

    @Test
    void driverProfileIsPostedToTheVersionedDriversPath() {
        AtomicReference<URI> seen = new AtomicReference<>();
        UserProvisioningClient client = new UserProvisioningClient(
                mock(WebClient.class), mock(WebClient.class), capturing("http://dispatch:9012/api", seen));

        client.createDriverProfile("user-2", "Ravi", "9876543210", "ravi@example.com", "CAB_ECONOMY", "KA01AB1234", DriverProfileDetails.NONE);

        assertEquals("http://dispatch:9012/api/v1/dispatch/drivers", seen.get().toString());
    }
}
