package com.rider.admin.integration.onboarding;

import com.rider.admin.integration.IntegrationConstants;
import com.rider.admin.shared.exception.riderException;
import com.rider.admin.testsupport.StubWebClient;
import com.rider.admin.testsupport.StubWebClient.Reply;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Which drivers finished onboarding: request shape, batching, the envelope, error translation and the service token. */
class OnboardingServiceClientTest {

    private static OnboardingServiceClient client(StubWebClient stub) {
        return new OnboardingServiceClient(stub.client(), StubWebClient.callers());
    }

    @Test
    void asksForTheTypeAndIdsAndReadsTheApprovedOnesFromTheEnvelope() {
        StubWebClient stub = StubWebClient.always(Reply.ok("{\"status\":true,\"data\":[\"d1\",\"d3\"]}"));

        assertThat(client(stub).approvedSubjects("DRIVER", List.of("d1", "d2", "d3"))).containsExactly("d1", "d3");
        assertThat(stub.last()).isEqualTo("GET " + IntegrationConstants.ONBOARDING_APPROVED_SUBJECTS_PATH + "?typeCode=DRIVER&subjectIds=d1,d2,d3");
    }

    @Test
    void batchesDeduplicatesAndSkipsBlankIdsAndAsksNothingForNone() {
        StubWebClient stub = StubWebClient.always(Reply.ok("{\"status\":true,\"data\":[\"d1\"]}"));
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < IntegrationConstants.ONBOARDING_MAX_BATCH + 1; i++) ids.add("d" + i);
        ids.addAll(Arrays.asList("d1", " ", null));

        assertThat(client(stub).approvedSubjects("DRIVER", ids)).containsExactly("d1");
        assertThat(stub.seen()).hasSize(2);

        StubWebClient none = StubWebClient.always(Reply.ok("{}"));
        assertThat(client(none).approvedSubjects("DRIVER", List.of())).isEmpty();
        assertThat(client(none).approvedSubjects("DRIVER", null)).isEmpty();
        assertThat(none.seen()).isEmpty();
    }

    @Test
    void anEmptyAnswerIsNoneAndAnOutageIsA503() {
        assertThat(client(StubWebClient.always(Reply.ok("{\"status\":true}"))).approvedSubjects("DRIVER", List.of("d1"))).isEmpty();
        assertThatThrownBy(() -> client(StubWebClient.always(Reply.status(HttpStatus.SERVICE_UNAVAILABLE))).approvedSubjects("DRIVER", List.of("d1")))
                .isInstanceOfSatisfying(riderException.class, e -> assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
    }

    @Test
    void theServiceTokenCarriesTheServiceRoleAndExpiresInMinutes() {
        String secret = "0123456789abcdef0123456789abcdef-secret";
        Instant now = Instant.parse("2026-11-08T05:00:00Z");
        String token = new OnboardingServiceTokenProvider(secret, Clock.fixed(now, ZoneOffset.UTC)).mintServiceToken();

        Claims claims = Jwts.parserBuilder().setSigningKey(Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8)))
                .setClock(() -> java.util.Date.from(now)).build().parseClaimsJws(token).getBody();
        assertThat(claims.get(IntegrationConstants.ONBOARDING_ROLE_CLAIM, String.class)).isEqualTo("SERVICE");
        assertThat(claims.getSubject()).isEqualTo(IntegrationConstants.ONBOARDING_SERVICE_SUBJECT);
        assertThat(claims.getExpiration().toInstant()).isEqualTo(now.plus(IntegrationConstants.ONBOARDING_SERVICE_TOKEN_TTL));
    }
}
