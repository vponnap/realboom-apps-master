package com.rider.onboardingservice.integration.provisioning;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.codec.HttpMessageWriter;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.mock.http.client.reactive.MockClientHttpRequest;
import org.springframework.web.reactive.function.BodyInserter;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.ExchangeStrategies;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

/** The driver profile carries the registration's date of birth and payout account, and the account number never leaks. */
@ExtendWith(OutputCaptureExtension.class)
class UserProvisioningDriverProfileTest {

    private static final String ACCOUNT_NUMBER = "123456789012";

    /** A Rider_DispatchService stand-in that keeps the JSON body and answers with {@code status}/{@code responseBody}. */
    private static UserProvisioningClient dispatch(AtomicReference<String> body, HttpStatus status, String responseBody) {
        WebClient web = WebClient.builder()
                .baseUrl("http://dispatch:9012/api")
                .exchangeFunction(request -> {
                    MockClientHttpRequest out = new MockClientHttpRequest(request.method(), request.url());
                    return request.body().insert(out, new BodyInserter.Context() {
                                @Override
                                public List<HttpMessageWriter<?>> messageWriters() {
                                    return ExchangeStrategies.withDefaults().messageWriters();
                                }

                                @Override
                                public Optional<ServerHttpRequest> serverRequest() {
                                    return Optional.empty();
                                }

                                @Override
                                public Map<String, Object> hints() {
                                    return Map.of();
                                }
                            })
                            .then(Mono.defer(out::getBodyAsString))
                            .doOnNext(body::set)
                            .thenReturn(ClientResponse.create(status)
                                    .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                                    .body(responseBody)
                                    .build());
                })
                .build();
        return new UserProvisioningClient(mock(WebClient.class), mock(WebClient.class), web);
    }

    private static DriverProfileDetails details(String bankName) {
        return new DriverProfileDetails("1990-05-17",
                new DriverProfileDetails.PayoutAccount("Ravi Kumar", ACCOUNT_NUMBER, "hdfc0001234", bankName));
    }

    @Test
    void dateOfBirthAndPayoutAccountAreSentWithTheIfscUpperCased() throws Exception {
        AtomicReference<String> body = new AtomicReference<>();

        dispatch(body, HttpStatus.OK, "{}").createDriverProfile("d1", "Ravi Kumar", "+919876543210", "r@x.com",
                "AUTO", "AP09X1234", details("HDFC Bank"));

        JsonNode sent = new ObjectMapper().readTree(body.get());
        assertEquals("d1", sent.path("driverId").asText());
        assertEquals("1990-05-17", sent.path("dateOfBirth").asText());
        JsonNode payout = sent.path("payoutAccount");
        assertEquals("Ravi Kumar", payout.path("accountHolderName").asText());
        assertEquals(ACCOUNT_NUMBER, payout.path("accountNumber").asText());
        assertEquals("HDFC0001234", payout.path("ifscCode").asText());
        assertEquals("HDFC Bank", payout.path("bankName").asText());
    }

    @Test
    void absentDetailsAreOmittedRatherThanSentEmpty() throws Exception {
        AtomicReference<String> body = new AtomicReference<>();

        dispatch(body, HttpStatus.OK, "{}").createDriverProfile("d1", "n", "m", "e", "v", "n", DriverProfileDetails.NONE);
        JsonNode sent = new ObjectMapper().readTree(body.get());
        assertFalse(sent.has("dateOfBirth"));
        assertFalse(sent.has("payoutAccount"));

        dispatch(body, HttpStatus.OK, "{}").createDriverProfile("d1", "n", "m", "e", "v", "n", details(null));
        sent = new ObjectMapper().readTree(body.get());
        assertFalse(sent.path("payoutAccount").has("bankName"));

        dispatch(body, HttpStatus.OK, "{}").createDriverProfile("d1", "n", "m", "e", "v", "n",
                new DriverProfileDetails("  ", null));
        assertFalse(new ObjectMapper().readTree(body.get()).has("dateOfBirth"));
    }

    @Test
    void anExistingProfileStillCountsAsDone() {
        assertDoesNotThrow(() -> dispatch(new AtomicReference<>(), HttpStatus.CONFLICT, "{\"message\":\"Driver already exists\"}")
                .createDriverProfile("d1", "n", "m", "e", "v", "n", details(null)));
    }

    @Test
    void theAccountNumberIsMaskedInTheLogAndTheRejectionReasonEvenWhenEchoedBack(CapturedOutput output) {
        String echoed = "{\"message\":\"payoutAccount.accountNumber " + ACCOUNT_NUMBER + " is not valid\"}";

        ProfileCreationException rejected = assertThrows(ProfileCreationException.class,
                () -> dispatch(new AtomicReference<>(), HttpStatus.BAD_REQUEST, echoed)
                        .createDriverProfile("d1", "n", "m", "e", "v", "n", details(null)));

        assertFalse(rejected.getMessage().contains(ACCOUNT_NUMBER));
        assertTrue(rejected.getMessage().contains("payoutAccount.accountNumber *** is not valid"));
        assertTrue(output.getAll().contains("driverId=d1"));
        assertFalse(output.getAll().contains(ACCOUNT_NUMBER));
    }

    @Test
    void thePayoutAccountNeverPrintsItsNumber() {
        assertFalse(details(null).toString().contains(ACCOUNT_NUMBER));
        assertFalse(details(null).payoutAccount().toString().contains(ACCOUNT_NUMBER));
    }

    @Test
    void maskingLeavesTextAloneWithoutASecret() {
        assertEquals("abc", SecretMasking.mask("abc", null));
        assertEquals("abc", SecretMasking.mask("abc", " "));
        assertEquals(null, SecretMasking.mask(null, "1"));
        assertEquals("a *** b", SecretMasking.mask("a 99 b", " 99 "));
    }
}
