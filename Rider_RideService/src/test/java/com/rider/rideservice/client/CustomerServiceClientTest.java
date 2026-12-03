package com.rider.rideservice.client;

import com.railcab.resilient.ResilienceProfile;
import com.railcab.resilient.ResilientCaller;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Mono;

import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/** Unit tests of the HTTP mapping; timeout and circuit-breaker behaviour is covered in the integration test. */
class CustomerServiceClientTest {

    private static CustomerServiceClient clientReturning(HttpStatus status, String json,
                                                         AtomicReference<HttpHeaders> seen) {
        WebClient webClient = WebClient.builder().exchangeFunction(request -> {
            if (seen != null) {
                seen.set(request.headers());
            }
            return Mono.just(ClientResponse.create(status)
                    .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                    .body(json).build());
        }).defaultHeader(CustomerClientConstants.SERVICE_TOKEN_HEADER, "svc-token").build();
        return new CustomerServiceClient(webClient, new ResilientCaller("customer-test", ResilienceProfile.defaults()
                .withCallTimeout(java.time.Duration.ofSeconds(1)).withMaxAttempts(1)
                .withBreaker(100, 50, 99f, java.time.Duration.ofSeconds(30))));
    }

    @Test
    void readsTheContact_sendsTheServiceTokenAndNoAuthorizationHeader() {
        var seen = new AtomicReference<HttpHeaders>();
        var client = clientReturning(HttpStatus.OK,
                "{\"name\":\"Asha\",\"phone\":\"+911234567890\"}", seen);

        var contact = client.findEmergencyContact("c1");

        assertThat(contact).isPresent();
        assertThat(contact.get().name()).isEqualTo("Asha");
        assertThat(contact.get().phone()).isEqualTo("+911234567890");
        assertThat(seen.get().getFirst(CustomerClientConstants.SERVICE_TOKEN_HEADER)).isEqualTo("svc-token");
        assertThat(seen.get().getFirst(HttpHeaders.AUTHORIZATION)).isNull();
    }

    @Test
    void noPhoneOnFile_isEmpty() {
        var client = clientReturning(HttpStatus.OK, "{\"name\":\"Asha\",\"phone\":\" \"}", null);

        assertThat(client.findEmergencyContact("c1")).isEmpty();
    }

    @Test
    void blankCustomer_isEmptyWithoutAnyCall() {
        var seen = new AtomicReference<HttpHeaders>();
        var client = clientReturning(HttpStatus.OK, "{}", seen);

        assertThat(client.findEmergencyContact(" ")).isEmpty();
        assertThat(client.findEmergencyContact(null)).isEmpty();
        assertThat(seen.get()).isNull();
    }

    @Test
    void notFoundOrForbidden_isEmptyNotAnError() {
        assertThat(clientReturning(HttpStatus.NOT_FOUND, "{}", null).findEmergencyContact("c1")).isEmpty();
        assertThat(clientReturning(HttpStatus.FORBIDDEN, "{}", null).findEmergencyContact("c1")).isEmpty();
    }

    @Test
    void serverError_degradesToNoContactAndNeverThrows() {
        var client = clientReturning(HttpStatus.INTERNAL_SERVER_ERROR, "{}", null);

        assertThat(client.findEmergencyContact("c1")).isEmpty();
    }

    @Test
    void customerPhone_isReadFromTheInternalCustomerWithTheServiceToken() {
        var seen = new AtomicReference<HttpHeaders>();
        var client = clientReturning(HttpStatus.OK,
                "{\"id\":\"c1\",\"name\":\"Asha\",\"phoneNumber\":\" +919876543210 \",\"status\":\"ACTIVE\"}", seen);

        assertThat(client.findCustomerPhone("c1")).contains("+919876543210");
        assertThat(seen.get().getFirst(CustomerClientConstants.SERVICE_TOKEN_HEADER)).isEqualTo("svc-token");
    }

    @Test
    void customerPhone_missingBlankUnknownOrDownIsEmptyAndNeverThrows() {
        assertThat(clientReturning(HttpStatus.OK, "{\"id\":\"c1\"}", null).findCustomerPhone("c1")).isEmpty();
        assertThat(clientReturning(HttpStatus.OK, "{\"id\":\"c1\",\"phoneNumber\":\" \"}", null).findCustomerPhone("c1"))
                .isEmpty();
        assertThat(clientReturning(HttpStatus.NOT_FOUND, "{}", null).findCustomerPhone("c1")).isEmpty();
        assertThat(clientReturning(HttpStatus.INTERNAL_SERVER_ERROR, "{}", null).findCustomerPhone("c1")).isEmpty();
        var seen = new AtomicReference<HttpHeaders>();
        var client = clientReturning(HttpStatus.OK, "{}", seen);
        assertThat(client.findCustomerPhone(null)).isEmpty();
        assertThat(client.findCustomerPhone(" ")).isEmpty();
        assertThat(seen.get()).isNull();
    }
}
