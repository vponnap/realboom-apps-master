package com.matrimonial.api.service.onboarding;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.matrimonial.api.config.InternalServiceProperties;
import com.matrimonial.api.config.OnboardingServiceProperties;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.dto.CreateProfileRequest;
import com.matrimonial.api.service.workflow.ServiceTokens;
import com.railcab.resilient.CorrelationIdPropagation;
import com.railcab.resilient.DownstreamUnavailableException;
import com.railcab.resilient.ResilienceProfile;
import com.railcab.resilient.ResilientCaller;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.codec.HttpMessageWriter;
import org.springframework.mock.http.client.reactive.MockClientHttpRequest;
import org.springframework.web.reactive.function.BodyInserter;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.ExchangeFunction;
import org.springframework.web.reactive.function.client.ExchangeStrategies;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import org.springframework.http.server.reactive.ServerHttpRequest;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * The onboarding record call: what it sends (type, account, answers without any fee details, service token, organization,
 * correlation id), that it is retried only on transient failures, and that a failure is logged without personal data and
 * never reaches the agent's request. No real network: the WebClient's exchange is stubbed.
 */
class OnboardingRecordClientTest {

    private static final String SECRET = "0123456789abcdef0123456789abcdef-test-secret";
    private static final String EMAIL = "asha@example.com";
    private static final String MOBILE = "+919876543210";

    private final List<ClientRequest> requests = new CopyOnWriteArrayList<>();
    private ListAppender<ILoggingEvent> logs;
    private Logger logger;

    @BeforeEach
    void captureLogs() {
        logger = (Logger) LoggerFactory.getLogger(OnboardingRecordClient.class);
        logs = new ListAppender<>();
        logs.start();
        logger.addAppender(logs);
    }

    @AfterEach
    void cleanUp() {
        logger.detachAppender(logs);
        MDC.clear();
    }

    /** A client whose calls are answered by {@code exchange}, with the real token filter and a fast resilience profile. */
    private OnboardingRecordClient client(ExchangeFunction exchange, boolean enabled, boolean hasSecret) {
        ExchangeFunction recording = request -> {
            requests.add(request);
            return exchange.exchange(request);
        };
        WebClient webClient = WebClient.builder().baseUrl("http://onboarding.test")
                .filter(CorrelationIdPropagation.filter())
                .filter(ServiceTokens.filter(SECRET, "matrimonial-api"))
                .exchangeFunction(recording)
                .build();
        ResilientCaller caller = new ResilientCaller("onboarding-test", ResilienceProfile.defaults()
                .withCallTimeout(Duration.ofSeconds(2)).withMaxAttempts(OnboardingRecordConstants.MAX_ATTEMPTS));
        return new OnboardingRecordClient(webClient, caller, enabled, hasSecret);
    }

    private static Mono<ClientResponse> respond(HttpStatus status) {
        return Mono.just(ClientResponse.create(status).build());
    }

    private static CreateProfileRequest profile() {
        CreateProfileRequest profile = new CreateProfileRequest();
        profile.setFullName("Asha Rao");
        profile.setGender(DomainEnums.Gender.FEMALE);
        profile.setDateOfBirth(LocalDate.of(1995, 4, 12));
        profile.setCity("Pune");
        profile.setAboutMe("  ");
        return profile;
    }

    private static Map<String, Object> bodyOf(ClientRequest request) throws Exception {
        MockClientHttpRequest captured = new MockClientHttpRequest(HttpMethod.POST, "/");
        request.body().insert(captured, new BodyInserter.Context() {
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
        }).block();
        return new ObjectMapper().readValue(captured.getBodyAsString().block(), new TypeReference<>() {
        });
    }

    private List<String> warnings() {
        return logs.list.stream().filter(e -> e.getLevel() == Level.WARN).map(ILoggingEvent::getFormattedMessage).toList();
    }

    @Test
    @SuppressWarnings("unchecked")
    void sendsTheSignupWithTheServiceTokenOrganizationAndCorrelationId() throws Exception {
        MDC.put(CorrelationIdPropagation.MDC_KEY, "corr-1");

        client(r -> respond(HttpStatus.CREATED), true, true)
                .record("user-1", "org-a", EMAIL, MOBILE, profile()).block();

        assertThat(requests).hasSize(1);
        ClientRequest request = requests.get(0);
        assertThat(request.method()).isEqualTo(HttpMethod.POST);
        assertThat(request.url().getPath()).isEqualTo("/api/v1/internal/submissions/record");
        assertThat(request.headers().getFirst("X-Tenant-Id")).isEqualTo("org-a");
        assertThat(request.headers().getFirst(CorrelationIdPropagation.HEADER)).isEqualTo("corr-1");
        String token = request.headers().getFirst(HttpHeaders.AUTHORIZATION).substring("Bearer ".length());
        Claims claims = Jwts.parser().verifyWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8))).build()
                .parseSignedClaims(token).getPayload();
        assertThat(claims.get("role")).isEqualTo("SERVICE");

        Map<String, Object> body = bodyOf(request);
        assertThat(body).containsEntry("typeCode", "MATRIMONY_AGENT_MEMBER").containsEntry("subjectId", "user-1")
                .containsEntry("source", "AGENT").doesNotContainKey("tenantId");
        Map<String, Object> answers = (Map<String, Object>) body.get("answers");
        assertThat(answers).containsEntry("email", EMAIL).containsEntry("mobile", MOBILE)
                .containsEntry("fullName", "Asha Rao").containsEntry("gender", "FEMALE")
                .containsEntry("dateOfBirth", "1995-04-12").containsEntry("city", "Pune")
                .doesNotContainKeys("aboutMe", "feeCollected", "paymentMode", "paymentReference", "consentCollected",
                        "planId", "applicationCode", "password", "temporaryPassword");
        assertThat(logs.list).noneMatch(e -> e.getFormattedMessage().contains(EMAIL) || e.getFormattedMessage().contains(MOBILE));
    }

    @Test
    void withNoOrganizationNoTenantHeaderIsSent() {
        client(r -> respond(HttpStatus.OK), true, true).record("user-1", null, EMAIL, MOBILE, profile()).block();

        assertThat(requests.get(0).headers().containsKey("X-Tenant-Id")).isFalse();
    }

    @Test
    void aTransientFailureIsRetriedBecauseTheRecordIsAnUpsert() {
        AtomicInteger calls = new AtomicInteger();
        client(r -> respond(calls.getAndIncrement() == 0 ? HttpStatus.SERVICE_UNAVAILABLE : HttpStatus.OK), true, true)
                .record("user-1", "org-a", EMAIL, MOBILE, profile()).block();

        assertThat(calls.get()).isEqualTo(2);
    }

    @Test
    void anOnboardingOutageIsLoggedWithoutPersonalDataAndNeverThrown() {
        OnboardingRecordClient client = client(r -> respond(HttpStatus.INTERNAL_SERVER_ERROR), true, true);

        assertThatCode(() -> client.recordAgentSignup("user-1", "org-a", EMAIL, MOBILE, profile())).doesNotThrowAnyException();

        assertThat(warnings()).singleElement().satisfies(line -> {
            assertThat(line).contains("onboarding.record.failed", "user-1");
            assertThat(line).doesNotContain(EMAIL, MOBILE, "Asha");
        });
    }

    @Test
    void aHangingOnboardingServiceDoesNotHoldUpTheCaller() {
        OnboardingRecordClient client = client(r -> Mono.never(), true, true);
        long start = System.nanoTime();

        client.recordAgentSignup("user-1", "org-a", EMAIL, MOBILE, profile());

        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(1));
    }

    @Test
    void anErrorBeforeTheCallIsStillOnlyLogged() {
        ResilientCaller broken = mock(ResilientCaller.class);
        when(broken.call(any(), any())).thenThrow(new IllegalStateException("boom"));
        OnboardingRecordClient client = new OnboardingRecordClient(WebClient.create(), broken, true, true);

        assertThatCode(() -> client.recordAgentSignup("user-1", null, EMAIL, MOBILE, profile())).doesNotThrowAnyException();
        assertThat(warnings()).singleElement().satisfies(line -> assertThat(line).contains("IllegalStateException"));
    }

    @Test
    void nothingIsSentWhenRecordingIsOff() {
        client(r -> respond(HttpStatus.OK), false, true).recordAgentSignup("user-1", "org-a", EMAIL, MOBILE, profile());

        assertThat(requests).isEmpty();
        assertThat(warnings()).isEmpty();
    }

    @Test
    void nothingIsSentWithoutAServiceSecretAndThatIsWarnedAbout() {
        client(r -> respond(HttpStatus.OK), true, false).recordAgentSignup("user-1", "org-a", EMAIL, MOBILE, profile());

        assertThat(requests).isEmpty();
        assertThat(warnings()).singleElement().satisfies(line -> assertThat(line).contains("onboarding.record.skipped"));
    }

    @Test
    void theSpringConstructorReadsItsSettings() {
        OnboardingServiceProperties properties = new OnboardingServiceProperties();
        properties.setRecordAgentSignups(true);
        properties.setTimeoutMs(10);
        InternalServiceProperties internal = new InternalServiceProperties();
        internal.setWorkflowJwtSecret(" ");

        new OnboardingRecordClient(properties, internal).recordAgentSignup("user-1", "org-a", EMAIL, MOBILE, profile());

        assertThat(warnings()).singleElement().satisfies(line -> assertThat(line).contains("onboarding.record.skipped"));
    }

    @Test
    void failuresAreDescribedWithoutTheirMessages() {
        assertThat(OnboardingRecordClient.describe(WebClientResponseException.create(404, "Not Found", null, null, null)))
                .isEqualTo("HTTP 404");
        assertThat(OnboardingRecordClient.describe(new DownstreamUnavailableException("onboarding",
                DownstreamUnavailableException.Reason.TIMEOUT, null))).isEqualTo("unavailable TIMEOUT");
        assertThat(OnboardingRecordClient.describe(new IllegalArgumentException("asha@example.com")))
                .isEqualTo("IllegalArgumentException");
    }
}
