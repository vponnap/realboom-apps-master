package com.rider.onboardingservice.integration.provisioning;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MatrimonyProfileClientTest {
    private static Map<String, Object> answers() {
        Map<String, Object> answers = new LinkedHashMap<>();
        answers.put("fullName", "Asha Rao");
        answers.put("gender", "FEMALE");
        answers.put("dateOfBirth", "1999-04-12");
        answers.put("maritalStatus", "NEVER_MARRIED");
        answers.put("heightCm", 162);
        answers.put("annualIncome", "1200000");
        answers.put("city", "   ");
        answers.put("referralCode", "ABC12345");
        // collected by the form but not part of the profile
        answers.put("mobile", "+919876543210");
        answers.put("email", "asha@example.com");
        answers.put("acceptTerms", true);
        return answers;
    }

    private static WebClient respondingWith(HttpStatus status, String body, AtomicReference<ClientRequest> seen) {
        return WebClient.builder()
                .baseUrl("http://matrimony:8080/api")
                .exchangeFunction(request -> {
                    seen.set(request);
                    return Mono.just(ClientResponse.create(status)
                            .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                            .body(body).build());
                })
                .build();
    }

    @Test
    void postsTheProfileToTheInternalEndpoint() {
        AtomicReference<ClientRequest> seen = new AtomicReference<>();

        new MatrimonyProfileClient(respondingWith(HttpStatus.CREATED, "{}", seen)).createProfile("u-1", answers());

        assertEquals("http://matrimony:8080/api/v1/internal/profiles", seen.get().url().toString());
        assertEquals("POST", seen.get().method().name());
    }

    @Test
    void sendsOnlyTheProfileAnswersWithNumbersAsNumbersAndBlanksLeftOut() {
        Map<String, Object> profile = MatrimonyProfileClient.profileFrom(answers());

        assertEquals("Asha Rao", profile.get("fullName"));
        assertEquals("FEMALE", profile.get("gender"));
        assertEquals("1999-04-12", profile.get("dateOfBirth"));
        assertEquals(162L, profile.get("heightCm"));
        assertEquals(1_200_000L, profile.get("annualIncome"));
        assertFalse(profile.containsKey("city"), "a blank answer is not sent");
        assertFalse(profile.containsKey("mobile"));
        assertFalse(profile.containsKey("email"));
        assertFalse(profile.containsKey("acceptTerms"));
        assertFalse(profile.containsKey("referralCode"), "the referral code sits beside the profile, not inside it");
        assertNull(profile.get("education"));
    }

    @Test
    void aProfileThatAlreadyExistsCountsAsSuccessSoARetryIsSafe() {
        var client = new MatrimonyProfileClient(respondingWith(HttpStatus.CONFLICT,
                "{\"errorCode\":\"PROFILE_ALREADY_EXISTS\",\"message\":\"A profile already exists for this account\"}",
                new AtomicReference<>()));

        client.createProfile("u-1", answers());
    }

    @Test
    void anyOtherRejectionKeepsTheUserIdSoTheRetryOnlyCreatesTheProfile() {
        var client = new MatrimonyProfileClient(respondingWith(HttpStatus.BAD_REQUEST,
                "{\"errorCode\":\"VALIDATION_ERROR\"}", new AtomicReference<>()));

        ProfileCreationException e = assertThrows(ProfileCreationException.class, () -> client.createProfile("u-1", answers()));

        assertEquals("u-1", e.getUserId());
        assertTrue(e.getMessage().contains("matrimony profile"));
    }

    @Test
    void aValidationRejectionSaysWhichFieldWasWrongNotJustBadRequest() {
        var client = new MatrimonyProfileClient(respondingWith(HttpStatus.BAD_REQUEST,
                "{\"errorCode\":\"VALIDATION_ERROR\",\"fieldErrors\":{\"profile.dateOfBirth\":\"Date of birth must be in the past\"}}",
                new AtomicReference<>()));

        ProfileCreationException e = assertThrows(ProfileCreationException.class, () -> client.createProfile("u-1", answers()));

        assertEquals("u-1", e.getUserId());
        assertTrue(e.getMessage().endsWith("rejected: Date of birth must be in the past"), e.getMessage());
    }

    @Test
    void anUnreachableServiceIsAProfileFailureNotALostAccount() {
        WebClient down = WebClient.builder().baseUrl("http://matrimony:8080/api")
                .exchangeFunction(request -> Mono.error(new IllegalStateException("connection refused"))).build();

        ProfileCreationException e = assertThrows(ProfileCreationException.class,
                () -> new MatrimonyProfileClient(down).createProfile("u-9", answers()));

        assertEquals("u-9", e.getUserId());
    }

    @Test
    void theSelfiesDocumentIdIsSentSoTheProfileCanUseItAsAPhoto() {
        Map<String, Object> withSelfie = new java.util.HashMap<>(answers());
        withSelfie.put("selfie", "doc-77");

        Map<String, Object> body = MatrimonyProfileClient.requestBody("u-1", withSelfie);

        assertEquals(java.util.List.of("doc-77"), body.get("photoDocumentIds"));
        assertEquals("u-1", body.get("userId"));
        org.junit.jupiter.api.Assertions.assertFalse(MatrimonyProfileClient.requestBody("u-1", answers()).containsKey("photoDocumentIds"));
    }
}
