package com.matrimonial.api.dto;

import com.matrimonial.api.domain.DomainEnums;
import com.railcab.phone.validation.ValidPhone;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * An agent registering a customer and their profile on the customer's behalf. The customer's account is created in the
 * identity service and they sign in with a one-time code, so no password is set here.
 */
@Data
public class AgentAddCustomerRequest {

    @NotBlank(message = "Email is required")
    @Email(message = "Email must be valid")
    private String email;

    /**
     * The customer's mobile number, of any country: with a country code ({@code +1 415 555 2671}) or, without one, in the
     * platform's default region. With the email it identifies their account in the identity service.
     */
    @NotBlank(message = "Mobile number is required")
    @ValidPhone(message = "Mobile number must be a valid phone number (include the country code for a non-Indian number)")
    private String mobile;

    @NotNull
    @Valid
    private CreateProfileRequest profile;

    /**
     * Set when the agent has already collected the onboarding fee from the customer. The amount is
     * never taken from the client - it is always the configured fee.
     */
    private boolean feeCollected;

    /**
     * The plan the customer chose. When given, the amount collected is that plan's price; otherwise the configured
     * onboarding fee applies. The amount is never sent by the client.
     */
    @Size(max = 64)
    private String planId;

    /** The agent's consent that they collected the amount shown for the plan (required when a fee is collected). */
    private boolean consentCollected;

    private DomainEnums.OfflinePaymentMode paymentMode;

    @Size(max = 200)
    private String paymentReference;

    /**
     * The application code the web app is configured with (its profile). The customer is granted access to that application;
     * it must be one this API accepts, otherwise the API's own primary code is used.
     */
    @Size(max = 100)
    private String applicationCode;

    /**
     * Only for a caller who belongs to several franchises: which of them the customer is added under. It must be one of the
     * caller's own franchises (from their token); it never grants access to a franchise, and is ignored for a caller in none.
     */
    @Size(max = 64)
    private String franchiseId;
}
