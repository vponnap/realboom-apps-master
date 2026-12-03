package com.rider.admin.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.rider.admin.shared.exception.riderException;
import java.net.URI;
import org.junit.jupiter.api.Test;
import org.springframework.core.codec.DecodingException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.client.WebClientRequestException;

/** Whatever goes wrong talking to a sibling service reaches the admin UI as a clear 503 or 502, never as a bare 500. */
class InternalApiErrorsTest {

    private static final String RIDE = "RideService";

    @Test
    void aConnectionProblemIsAServiceUnavailable() {
        WebClientRequestException refused = new WebClientRequestException(new java.net.ConnectException("refused"), HttpMethod.GET,
                URI.create("http://ride/api/v1/internal/admin/rides/trend"), new HttpHeaders());

        assertThatThrownBy(() -> InternalApiErrors.call(RIDE, () -> { throw refused; }))
                .isInstanceOfSatisfying(riderException.class, e -> {
                    assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
                    assertThat(e.getMessage()).startsWith(RIDE).doesNotContain("refused").doesNotContain("http://");
                });
    }

    @Test
    void anAnswerThatCannotBeReadIsABadGateway() {
        DecodingException unreadable = new DecodingException("JSON decoding error: Cannot deserialize value of type `java.lang.String` from Array");

        assertThatThrownBy(() -> InternalApiErrors.call(RIDE, () -> { throw unreadable; }))
                .isInstanceOfSatisfying(riderException.class, e -> {
                    assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.BAD_GATEWAY);
                    assertThat(e.getMessage()).startsWith(RIDE).doesNotContain("Cannot deserialize");
                });
    }

    @Test
    void aBugInAdminItselfIsNotDisguisedAsADownstreamProblem() {
        IllegalStateException bug = new IllegalStateException("a bug");

        assertThatThrownBy(() -> InternalApiErrors.call(RIDE, () -> { throw bug; })).isSameAs(bug);
    }
}
