package com.railcab.train.booking;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.train.booking.AadhaarOtpUseCase.GenerateInput;
import com.railcab.train.booking.AadhaarOtpUseCase.VerifyInput;
import com.railcab.train.booking.dto.AadhaarOtpGenerateRequest;
import com.railcab.train.booking.dto.AadhaarOtpVerifyRequest;
import com.railcab.train.common.TrainException;
import com.railcab.train.irctc.IrctcClient;
import com.railcab.train.irctc.IrctcProperties;
import com.railcab.train.irctc.IrctcResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AadhaarOtpServiceTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private IrctcClient irctc;
    private AadhaarOtpService service;

    @BeforeEach
    void setUp() {
        irctc = mock(IrctcClient.class);
        when(irctc.properties()).thenReturn(new IrctcProperties("b", "t", "tb", "u", "http://auth", "p", "w",
                null, null, "m", "agentLogin", "pw"));
        service = new AadhaarOtpService(irctc);
    }

    private static JsonNode json(String s) throws Exception {
        return JSON.readTree(s);
    }

    @Test
    void generateRequiresConsentAndNeverCallsIrctcWithout() {
        assertThatThrownBy(() -> service.generate(new GenerateInput(new AadhaarOtpGenerateRequest(false))))
                .isInstanceOf(TrainException.class).hasMessage("Aadhaar consent is required");
        assertThatThrownBy(() -> service.generate(new GenerateInput(new AadhaarOtpGenerateRequest(null))))
                .isInstanceOf(TrainException.class);
        verify(irctc, never()).postResult(anyString(), any(), any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void generateSendsTwentyCharTransactionIdAndMapsAllValueTypes() throws Exception {
        when(irctc.postResult(anyString(), any(), any())).thenReturn(IrctcResult.ok(200,
                json("{\"status\":\"OK\",\"resendOTPTime\":30,\"resend_OTP_Left\":2.5}")));

        var out = service.generate(new GenerateInput(new AadhaarOtpGenerateRequest(true))).response();

        ArgumentCaptor<Object> body = ArgumentCaptor.forClass(Object.class);
        verify(irctc).postResult(eq("http://auth/authenticate/generateAuthentication"), body.capture(), eq(BookingConstants.AADHAAR_TIMEOUT));
        java.util.Map<String, Object> sent = (java.util.Map<String, Object>) body.getValue();
        assertThat(sent.get("clientTxnId").toString()).hasSize(20).isEqualTo(out.clientTransactionId());
        assertThat(sent).containsEntry("wsUserLogin", "agentLogin").containsEntry("aadhaarConsent", true);
        assertThat(out.status()).isEqualTo("OK");
        assertThat(out.resendOTPTime()).isEqualTo(30L);
        assertThat(out.resend_OTP_Left()).isEqualTo(2.5);
    }

    @Test
    void verifyMapsBooleanObjectAndMissingStatus() throws Exception {
        when(irctc.postResult(anyString(), any(), any())).thenReturn(
                IrctcResult.ok(200, json("{\"status\":true}")),
                IrctcResult.ok(200, json("{\"status\":{\"a\":1}}")),
                IrctcResult.ok(200, json("{\"status\":null}")));
        var request = new AadhaarOtpVerifyRequest("txn12345", "123456", true);

        assertThat(service.verify(new VerifyInput(request)).response().Message()).isEqualTo(true);
        assertThat(service.verify(new VerifyInput(request)).response().Message()).isEqualTo("{\"a\":1}");
        var last = service.verify(new VerifyInput(request)).response();
        assertThat(last.Message()).isNull();
        assertThat(last.clientTransactionId()).isEqualTo("txn12345");
    }

    @Test
    void verifyRequiresConsent() {
        assertThatThrownBy(() -> service.verify(new VerifyInput(new AadhaarOtpVerifyRequest("txn12345", "1", false))))
                .hasMessage("Aadhaar consent is required");
    }

    @Test
    void irctcFailuresAndErrorBodiesBecomeTypedErrors() throws Exception {
        when(irctc.postResult(anyString(), any(), any())).thenReturn(
                IrctcResult.failure(IrctcResult.Kind.TIMEOUT, 0, "t"),
                IrctcResult.failure(IrctcResult.Kind.CIRCUIT_OPEN, 0, "c"),
                IrctcResult.ok(200, json("{\"error\":\"Invalid OTP\"}")));
        var request = new AadhaarOtpVerifyRequest("txn12345", "1", true);
        assertThatThrownBy(() -> service.verify(new VerifyInput(request))).isInstanceOfSatisfying(TrainException.class,
                e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.GATEWAY_TIMEOUT));
        assertThatThrownBy(() -> service.verify(new VerifyInput(request))).isInstanceOfSatisfying(TrainException.class,
                e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_GATEWAY));
        assertThatThrownBy(() -> service.verify(new VerifyInput(request))).isInstanceOfSatisfying(TrainException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(e.getMessage()).isEqualTo("Invalid OTP");
        });
    }
}
