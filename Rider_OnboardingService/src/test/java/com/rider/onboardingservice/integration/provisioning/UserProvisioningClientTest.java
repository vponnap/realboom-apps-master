package com.rider.onboardingservice.integration.provisioning;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

/** What UAM and the profile services answer, and how each answer decides the outcome of provisioning. */
class UserProvisioningClientTest {

    private static WebClient answering(HttpStatus status, String body) {
        return WebClient.builder().baseUrl("http://x.test").exchangeFunction(request -> Mono.just(
                ClientResponse.create(status).header("Content-Type", MediaType.APPLICATION_JSON_VALUE).body(body).build())).build();
    }

    private static WebClient unreachable() {
        return WebClient.builder().baseUrl("http://x.test")
                .exchangeFunction(request -> Mono.error(new IllegalStateException("refused"))).build();
    }

    private static UserProvisioningClient uam(WebClient web) {
        return new UserProvisioningClient(web, mock(WebClient.class), mock(WebClient.class));
    }

    private static UserProvisioningClient customers(WebClient web) {
        return new UserProvisioningClient(mock(WebClient.class), web, mock(WebClient.class));
    }

    private static UserProvisioningClient drivers(WebClient web) {
        return new UserProvisioningClient(mock(WebClient.class), mock(WebClient.class), web);
    }

    @Test
    void registrationReturnsTheNewUserId() {
        assertEquals("u-1", uam(answering(HttpStatus.OK, "{\"success\":true,\"responseObject\":{\"userId\":\"u-1\"}}"))
                .registerUamUser("A", "+911", "a@b.co", "DRIVER"));
    }

    @Test
    void registrationFailuresCarryUamsReason() {
        ProvisioningException refused = assertThrows(ProvisioningException.class, () -> uam(
                answering(HttpStatus.OK, "{\"success\":false,\"message\":\"duplicate mobile\"}")).registerUamUser("A", "m", "e", "T"));
        assertTrue(refused.getMessage().contains("duplicate mobile"));

        assertThrows(ProvisioningException.class, () -> uam(answering(HttpStatus.OK, "null")).registerUamUser("A", "m", "e", "T"));
        assertThrows(ProvisioningException.class,
                () -> uam(answering(HttpStatus.OK, "{\"success\":true}")).registerUamUser("A", "m", "e", "T"));
        assertThrows(ProvisioningException.class,
                () -> uam(answering(HttpStatus.OK, "{\"success\":true,\"responseObject\":{\"userId\":\" \"}}")).registerUamUser("A", "m", "e", "T"));
    }

    @Test
    void validationErrorsFromUamAreSummarisedPerField() {
        String body = "{\"message\":\"Validation failed\",\"responseObject\":[{\"field\":\"mobile\",\"message\":\"invalid\"},{\"field\":\"\",\"message\":\"general\"}]}";
        ProvisioningException e = assertThrows(ProvisioningException.class,
                () -> uam(answering(HttpStatus.BAD_REQUEST, body)).registerUamUser("A", "m", "e", "T"));
        assertEquals("Rider_UAM registration rejected: mobile: invalid; general", e.getMessage());

        e = assertThrows(ProvisioningException.class,
                () -> uam(answering(HttpStatus.BAD_REQUEST, "{\"message\":\"Nope\"}")).registerUamUser("A", "m", "e", "T"));
        assertTrue(e.getMessage().endsWith("Nope"));

        e = assertThrows(ProvisioningException.class,
                () -> uam(answering(HttpStatus.BAD_REQUEST, "{\"x\":1}")).registerUamUser("A", "m", "e", "T"));
        assertTrue(e.getMessage().endsWith("{\"x\":1}"));

        e = assertThrows(ProvisioningException.class,
                () -> uam(answering(HttpStatus.BAD_REQUEST, "plain text")).registerUamUser("A", "m", "e", "T"));
        assertTrue(e.getMessage().endsWith("plain text"));

        e = assertThrows(ProvisioningException.class,
                () -> uam(answering(HttpStatus.BAD_REQUEST, "")).registerUamUser("A", "m", "e", "T"));
        assertTrue(e.getMessage().endsWith("Bad Request"));
    }

    @Test
    void aConflictFromRegistrationIsADuplicateAccountAndStillAProvisioningFailure() {
        DuplicateAccountException duplicate = assertThrows(DuplicateAccountException.class, () -> uam(answering(HttpStatus.CONFLICT,
                "{\"message\":\"An account with this phone number already exists.\"}")).registerUamUser("A", "m", "e", "DRIVER"));

        assertTrue(duplicate.getMessage().contains("already exists"));
        assertTrue(duplicate instanceof ProvisioningException);
        // any other refusal is not a duplicate
        ProvisioningException other = assertThrows(ProvisioningException.class,
                () -> uam(answering(HttpStatus.BAD_REQUEST, "{\"message\":\"Nope\"}")).registerUamUser("A", "m", "e", "T"));
        assertTrue(!(other instanceof DuplicateAccountException));
    }

    @Test
    void theLookUpReadsTheAccountUamHasForThePerson() {
        String body = "{\"success\":true,\"responseObject\":{\"found\":true,\"userId\":\"u-7\",\"mobileMatch\":true,\"emailMatch\":true,"
                + "\"active\":true,\"roles\":[\"driver\",\"CUSTOMER\"]}}";

        var account = uam(answering(HttpStatus.OK, body)).lookupUamAccount("+911", "a@b.co").orElseThrow();

        assertEquals("u-7", account.userId());
        assertTrue(account.mobileMatch() && account.emailMatch() && account.active());
        assertEquals(java.util.List.of("DRIVER", "CUSTOMER"), account.roles());
    }

    @Test
    void theLookUpGivesNoAccountWhenThereIsNoneOrTwoPeopleAreInvolvedOrUamCannotAnswer() {
        assertTrue(uam(answering(HttpStatus.OK, "{\"success\":true,\"responseObject\":{\"found\":false}}")).lookupUamAccount("m", "e").isEmpty());
        // the phone and the email belong to two different people: found, but no account to reuse
        assertTrue(uam(answering(HttpStatus.OK, "{\"success\":true,\"responseObject\":{\"found\":true,\"userId\":null,\"roles\":[]}}"))
                .lookupUamAccount("m", "e").isEmpty());
        assertTrue(uam(answering(HttpStatus.OK, "{\"success\":false,\"message\":\"no\"}")).lookupUamAccount("m", "e").isEmpty());
        assertTrue(uam(answering(HttpStatus.OK, "null")).lookupUamAccount("m", "e").isEmpty());
        assertTrue(uam(answering(HttpStatus.UNAUTHORIZED, "{}")).lookupUamAccount("m", "e").isEmpty());
        assertTrue(uam(unreachable()).lookupUamAccount("m", null).isEmpty());
    }

    @Test
    void uamBeingDownIsAProvisioningFailure() {
        ProvisioningException e = assertThrows(ProvisioningException.class,
                () -> uam(unreachable()).registerUamUser("A", "m", "e", "T"));
        assertTrue(e.getMessage().contains("Unable to reach Rider_UAM"));
    }

    @Test
    void profileCreationSucceedsOrTreatsAlreadyExistsAsDone() {
        assertDoesNotThrow(() -> customers(answering(HttpStatus.OK, "{}")).createCustomerProfile("c", "n", "m", "e", "city"));
        assertDoesNotThrow(() -> customers(answering(HttpStatus.CONFLICT, "Customer ALREADY EXISTS"))
                .createCustomerProfile("c", "n", "m", "e", "city"));
        assertDoesNotThrow(() -> drivers(answering(HttpStatus.OK, "{}")).createDriverProfile("d", "n", "m", "e", "v", "n", DriverProfileDetails.NONE));
        assertDoesNotThrow(() -> drivers(answering(HttpStatus.CONFLICT, "driver already exists"))
                .createDriverProfile("d", "n", "m", "e", "v", "n", DriverProfileDetails.NONE));
    }

    @Test
    void profileFailuresKeepTheUserIdSoTheRetryOnlyCreatesTheProfile() {
        ProfileCreationException rejected = assertThrows(ProfileCreationException.class,
                () -> customers(answering(HttpStatus.BAD_REQUEST, "{\"message\":\"bad city\"}")).createCustomerProfile("c1", "n", "m", "e", "city"));
        assertEquals("c1", rejected.getUserId());
        assertTrue(rejected.getMessage().contains("bad city"));

        ProfileCreationException down = assertThrows(ProfileCreationException.class,
                () -> customers(unreachable()).createCustomerProfile("c2", "n", "m", "e", "city"));
        assertEquals("c2", down.getUserId());
        assertTrue(down.getMessage().contains("could not be reached"));

        ProfileCreationException driverRejected = assertThrows(ProfileCreationException.class,
                () -> drivers(answering(HttpStatus.BAD_REQUEST, "no vehicle")).createDriverProfile("d1", "n", "m", "e", "v", "n", DriverProfileDetails.NONE));
        assertEquals("d1", driverRejected.getUserId());
        assertTrue(driverRejected.getMessage().contains("no vehicle"));

        ProfileCreationException driverDown = assertThrows(ProfileCreationException.class,
                () -> drivers(unreachable()).createDriverProfile("d2", "n", "m", "e", "v", "n", DriverProfileDetails.NONE));
        assertEquals("d2", driverDown.getUserId());
    }
}
