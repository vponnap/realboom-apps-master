package com.railcab.train.booking;

import com.railcab.train.booking.dto.AadhaarOtpGenerateRequest;
import com.railcab.train.booking.dto.AadhaarOtpGenerateResponse;
import com.railcab.train.booking.dto.AadhaarOtpVerifyRequest;
import com.railcab.train.booking.dto.AadhaarOtpVerifyResponse;

/**
 * Aadhaar OTP authentication that IRCTC requires before some bookings. Both steps need the caller's
 * explicit consent in the request; Aadhaar numbers and OTPs are never logged or stored.
 */
public interface AadhaarOtpUseCase {

    /**
     * Asks IRCTC to send an OTP.
     *
     * @param input the consent
     * @return the transaction id and IRCTC status
     */
    GenerateOutput generate(GenerateInput input);

    /**
     * Verifies the OTP with IRCTC.
     *
     * @param input transaction id, OTP and consent
     * @return the IRCTC status
     */
    VerifyOutput verify(VerifyInput input);

    /** Input of {@link #generate}. */
    record GenerateInput(AadhaarOtpGenerateRequest request) {
    }

    /** Output of {@link #generate}. */
    record GenerateOutput(AadhaarOtpGenerateResponse response) {
    }

    /** Input of {@link #verify}. */
    record VerifyInput(AadhaarOtpVerifyRequest request) {
    }

    /** Output of {@link #verify}. */
    record VerifyOutput(AadhaarOtpVerifyResponse response) {
    }
}
