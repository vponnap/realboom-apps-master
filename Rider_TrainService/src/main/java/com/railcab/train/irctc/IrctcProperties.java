package com.railcab.train.irctc;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Binds {@code railcab.train.irctc.*}. The service endpoints are required: there is no default in the
 * base configuration, so a deployment that forgets them fails at startup instead of silently talking to
 * the IRCTC staging environment (the {@code dev} profile supplies the staging URLs explicitly).
 *
 * @param baseUrl        train enquiry web services (search, availability, schedule, PNR)
 * @param tktBaseUrl     ticket web services (cancel, TDR, Vikalp, boarding change, refund details)
 * @param tabkhBaseUrl   booking history web services
 * @param userRegBaseUrl IRCTC user registration web services
 * @param authBaseUrl    IRCTC authentication web services (Aadhaar OTP)
 * @param profileBaseUrl IRCTC profile web services (user status)
 * @param wsapLoginUrl   IRCTC web view login page the in-app browser is sent to
 * @param basicAuthUser  HTTP basic user for the IRCTC web services
 * @param basicAuthPass  HTTP basic password for the IRCTC web services
 * @param masterId       agent master id
 * @param wsUserLogin    web service user login
 * @param wsTxnPass      web service transaction password
 */
@Validated
@ConfigurationProperties(prefix = "railcab.train.irctc")
public record IrctcProperties(
        @NotBlank String baseUrl,
        @NotBlank String tktBaseUrl,
        @NotBlank String tabkhBaseUrl,
        @NotBlank String userRegBaseUrl,
        @NotBlank String authBaseUrl,
        @NotBlank String profileBaseUrl,
        @NotBlank String wsapLoginUrl,
        String basicAuthUser,
        String basicAuthPass,
        String masterId,
        String wsUserLogin,
        String wsTxnPass) {
}
