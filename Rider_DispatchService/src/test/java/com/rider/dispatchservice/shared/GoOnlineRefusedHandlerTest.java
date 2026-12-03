package com.rider.dispatchservice.shared;

import com.rider.dispatchservice.shared.dto.ResponseObject;
import com.rider.dispatchservice.shared.exception.GlobalExceptionHandler;
import com.rider.dispatchservice.shared.exception.GoOnlineRefusedException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;

/** A go-online refusal reaches the Driver app with its status, message and the code it acts on. */
class GoOnlineRefusedHandlerTest {

    @Test
    void theRefusalCarriesItsCodeAndStatus() {
        ResponseEntity<ResponseObject> answer = new GlobalExceptionHandler().handleGoOnlineRefused(
                new GoOnlineRefusedException("SUBSCRIPTION_REQUIRED", "Subscribe to a driver plan to go online.", HttpStatus.CONFLICT));

        assertThat(answer.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(answer.getBody()).isNotNull();
        assertThat(answer.getBody().isStatus()).isFalse();
        assertThat(answer.getBody().getErrorCode()).isEqualTo("SUBSCRIPTION_REQUIRED");
        assertThat(answer.getBody().getErrorMsg()).isEqualTo("Subscribe to a driver plan to go online.");
    }
}
