package com.railcab.train.booking;

import com.fasterxml.jackson.databind.JsonNode;
import com.railcab.train.booking.dto.AadhaarOtpGenerateResponse;
import com.railcab.train.booking.dto.AadhaarOtpVerifyResponse;
import com.railcab.train.common.TrainException;
import com.railcab.train.irctc.IrctcClient;
import com.railcab.train.irctc.IrctcResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Implements {@link AadhaarOtpUseCase} on top of the IRCTC authentication web service. The consent
 * flag is validated on the request and forwarded as given (Aditya hard-coded it to true). Only the
 * transaction id and the outcome are logged.
 */
@Service
public class AadhaarOtpService implements AadhaarOtpUseCase {

    private static final Logger log = LoggerFactory.getLogger(AadhaarOtpService.class);

    private final IrctcClient irctc;

    /**
     * @param irctc the IRCTC transport
     */
    public AadhaarOtpService(IrctcClient irctc) {
        this.irctc = irctc;
    }

    @Override
    public GenerateOutput generate(GenerateInput input) {
        requireConsent(input.request().aadhaarConsent());
        // IRCTC's clientTxnId must be 5-20 alphanumerics, so a 32-char UUID is truncated.
        String clientTransactionId = UUID.randomUUID().toString().replace("-", "").substring(0, 20);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("clientTxnId", clientTransactionId);
        body.put("wsUserLogin", irctc.properties().wsUserLogin());
        body.put("aadhaarConsent", true);

        JsonNode data = call("/authenticate/generateAuthentication", body, "OTP generation");
        log.info("train.aadhaar_otp.generated clientTxnId={}", clientTransactionId);
        return new GenerateOutput(new AadhaarOtpGenerateResponse(clientTransactionId, plain(data.get("status")),
                plain(data.get("resendOTPTime")), plain(data.get("resend_OTP_Left"))));
    }

    @Override
    public VerifyOutput verify(VerifyInput input) {
        var request = input.request();
        requireConsent(request.aadhaarConsent());
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("clientTxnId", request.clientTransactionId());
        body.put("wsUserLogin", irctc.properties().wsUserLogin());
        body.put("captchaAns", request.otp());
        body.put("aadhaarConsent", true);

        JsonNode data = call("/authenticate/verifyAuthentication", body, "OTP verification");
        log.info("train.aadhaar_otp.verified clientTxnId={}", request.clientTransactionId());
        return new VerifyOutput(new AadhaarOtpVerifyResponse(plain(data.get("status")), request.clientTransactionId()));
    }

    private JsonNode call(String path, Map<String, Object> body, String what) {
        IrctcResult result = irctc.postResult(irctc.properties().authBaseUrl() + path, body, BookingConstants.AADHAAR_TIMEOUT);
        if (!result.isOk()) {
            HttpStatus status = result.kind() == IrctcResult.Kind.TIMEOUT ? HttpStatus.GATEWAY_TIMEOUT : HttpStatus.BAD_GATEWAY;
            log.warn("train.aadhaar_otp.failed op={} kind={}", path, result.kind());
            throw new TrainException("IRCTC " + what + " request failed", status);
        }
        JsonNode data = result.body();
        if (data.hasNonNull("error")) {
            throw new TrainException(data.get("error").asText(), HttpStatus.BAD_REQUEST);
        }
        return data;
    }

    private static void requireConsent(Boolean consent) {
        if (!Boolean.TRUE.equals(consent)) {
            throw new TrainException("Aadhaar consent is required");
        }
    }

    private static Object plain(JsonNode node) {
        if (node == null || node.isNull() || node.isMissingNode()) {
            return null;
        }
        if (node.isTextual()) {
            return node.asText();
        }
        if (node.isBoolean()) {
            return node.asBoolean();
        }
        if (node.isIntegralNumber()) {
            return node.asLong();
        }
        if (node.isNumber()) {
            return node.asDouble();
        }
        return node.toString();
    }
}
