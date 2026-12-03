package com.rider.onboardingservice.integration.provisioning;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilientCaller;
import com.rider.onboardingservice.common.OnboardingCommonConstants;
import com.rider.onboardingservice.integration.OutboundCallProfiles;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * HTTP client for the three services an approved onboarding submission must call to actually
 * provision an applicant's account: Rider_UAM (the identity itself) and, per applicant type,
 * Rider_CustomerService or Rider_DispatchService (the type-specific profile row). Modeled on
 * WorkflowServiceClient's structure (WebClient injection by @Qualifier, defensive JsonNode
 * parsing, WebClientResponseException summarization) -- see that class for the reasoning this
 * mirrors.
 */
@Component
@Slf4j
public class UserProvisioningClient {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final WebClient uamWebClient;
    private final WebClient customerServiceWebClient;
    private final WebClient dispatchServiceWebClient;

    /** The shared service token UAM's internal look-up asks for; field-injected so the constructor the tests use does not change. Blank when not configured. */
    @Value("${rider.internal.service-token:}")
    private String serviceToken;

    /** Registering a UAM account has no idempotency key: UNSAFE, never repeated (a repeat could create a second account). */
    private final ResilientCaller uam = OutboundCallProfiles.uam();
    /**
     * Profile creation is SAFE to repeat: the internal customer endpoint and the driver endpoint both answer a second
     * create of the same id with an "already exists" error, which this client already treats as success.
     */
    private final ResilientCaller customers = OutboundCallProfiles.customerService();
    private final ResilientCaller drivers = OutboundCallProfiles.dispatchService();

    public UserProvisioningClient(
            @Qualifier("uamWebClient") WebClient uamWebClient,
            @Qualifier("customerServiceWebClient") WebClient customerServiceWebClient,
            @Qualifier("dispatchServiceWebClient") WebClient dispatchServiceWebClient) {
        this.uamWebClient = uamWebClient;
        this.customerServiceWebClient = customerServiceWebClient;
        this.dispatchServiceWebClient = dispatchServiceWebClient;
    }

    /** Creates the Rider_UAM account and returns its new user id. {@code userType} is UAM's
     *  own enum name (e.g. "CUSTOMER", "DRIVER"), matching this service's own type codes. */
    public String registerUamUser(String name, String mobile, String email, String userType) {
        Map<String, Object> requestObject = new LinkedHashMap<>();
        requestObject.put("name", name);
        requestObject.put("mobile", mobile);
        requestObject.put("email", email);
        requestObject.put("userType", userType);
        Map<String, Object> body = Map.of("requestObject", requestObject);

        try {
            JsonNode raw = uam.callBlocking(() -> uamWebClient.post()
                    .uri("/identity/auth/register")
                    .bodyValue(body)
                    .retrieve()
                    .bodyToMono(JsonNode.class), Idempotency.UNSAFE);
            if (raw == null || !raw.path("success").asBoolean(false)) {
                String message = raw != null ? raw.path("message").asText("unknown error") : "empty response";
                throw new ProvisioningException("Rider_UAM registration failed: " + message);
            }
            JsonNode responseObject = raw.get("responseObject");
            String userId = responseObject != null ? responseObject.path("userId").asText(null) : null;
            if (userId == null || userId.isBlank()) {
                throw new ProvisioningException("Rider_UAM registration response did not include a userId.");
            }
            return userId;
        } catch (ProvisioningException e) {
            throw e;
        } catch (WebClientResponseException e) {
            log.error("Rider_UAM register rejected for mobile={}: {} {}", mobile, e.getStatusCode(), e.getResponseBodyAsString());
            if (e.getStatusCode().value() == HttpStatus.CONFLICT.value()) {
                throw new DuplicateAccountException("Rider_UAM registration rejected: " + summarize(e));
            }
            throw new ProvisioningException("Rider_UAM registration rejected: " + summarize(e));
        } catch (Exception e) {
            log.error("Rider_UAM register call failed for mobile={}: {}", mobile, e.getMessage());
            throw new ProvisioningException("Unable to reach Rider_UAM to register the account.", e);
        }
    }

    /**
     * The account Rider_UAM already has for a person, as far as the phone number and the email tell.
     *
     * @param userId      the account; never null here (a phone number and an email that belong to two different people give no account)
     * @param mobileMatch the account uses the phone number
     * @param emailMatch  the account uses the email
     * @param active      the account is ACTIVE
     * @param roles       its roles, upper case
     */
    public record UamAccount(String userId, boolean mobileMatch, boolean emailMatch, boolean active, List<String> roles) {
    }

    /**
     * Asks Rider_UAM whether an account already uses the phone number or the email, without creating or changing anything. Used
     * after a registration was refused as a duplicate, to tell the person's own account from someone else's. Never throws: when
     * UAM cannot answer, or names no usable account, the answer is "no account" and the caller keeps its original refusal.
     */
    public Optional<UamAccount> lookupUamAccount(String mobile, String email) {
        Map<String, Object> requestObject = new LinkedHashMap<>();
        requestObject.put("mobile", mobile);
        if (email != null && !email.isBlank()) {
            requestObject.put("email", email);
        }
        Map<String, Object> body = Map.of("requestObject", requestObject);
        try {
            JsonNode raw = uam.callBlocking(() -> uamWebClient.post()
                    .uri(ApplicationProvisioningConstants.ACCOUNT_LOOKUP_PATH)
                    .header(ApplicationProvisioningConstants.SERVICE_TOKEN_HEADER, serviceToken == null ? "" : serviceToken)
                    .bodyValue(body)
                    .retrieve()
                    .bodyToMono(JsonNode.class), Idempotency.SAFE);
            if (raw == null || !raw.path("success").asBoolean(false)) {
                return Optional.empty();
            }
            JsonNode result = raw.path("responseObject");
            String userId = result.path("userId").asText(null);
            if (!result.path("found").asBoolean(false) || userId == null || userId.isBlank()) {
                return Optional.empty();
            }
            List<String> roles = new ArrayList<>();
            result.path("roles").forEach(role -> roles.add(role.asText("").toUpperCase(Locale.ROOT)));
            return Optional.of(new UamAccount(userId, result.path("mobileMatch").asBoolean(false), result.path("emailMatch").asBoolean(false),
                    result.path("active").asBoolean(false), List.copyOf(roles)));
        } catch (Exception e) {
            log.warn("Rider_UAM account look-up failed for mobile={}: {}", mobile, e.getMessage());
            return Optional.empty();
        }
    }

    // Both services version their controllers (/api/v1/internal/customers, /api/v1/dispatch/drivers) and the configured
    // base URLs end at "/api" -- the same split the mobile apps use (base + "/v1/..."). Posting to a
    // bare "/customers" or "/drivers" hits no controller and fails as "No static resource".
    /** Creates the Rider_CustomerService profile. A failure is propagated (the caller records it
     *  and the submission can be retried): a login with no profile row makes every profile screen
     *  in the app 404. "Already exists" counts as success, which makes retries idempotent. */
    public void createCustomerProfile(String customerId, String name, String mobile, String email, String city) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("customerId", customerId);
        body.put("name", name);
        body.put("phoneNumber", mobile);
        body.put("email", email);
        body.put("city", city);
        try {
            // The service-only internal path: Rider_CustomerService accepts X-Rider-Service-Token only
            // under /api/v1/internal/**; the public /v1/customers needs an end-user JWT, which this
            // call never has (the applicant has no session yet) and answered 401.
            customers.callBlocking(() -> customerServiceWebClient.post()
                    .uri("/v1/internal/customers")
                    .bodyValue(body)
                    .retrieve()
                    .toBodilessEntity(), Idempotency.SAFE);
        } catch (WebClientResponseException e) {
            if (alreadyExists(e)) {
                return;
            }
            log.error("Rider_CustomerService profile creation failed for customerId={}: {} {}",
                    customerId, e.getStatusCode(), e.getResponseBodyAsString());
            throw new ProfileCreationException(customerId,
                    "Account was created but the customer profile was rejected: " + summarize(e));
        } catch (Exception e) {
            log.error("Rider_CustomerService profile creation call failed for customerId={}: {}", customerId, e.getMessage());
            throw new ProfileCreationException(customerId,
                    "Account was created but Rider_CustomerService could not be reached to create the profile.");
        }
    }

    /**
     * Same required-and-idempotent behaviour as createCustomerProfile above. Also carries the registration's date of birth
     * and payout bank account ({@code details}), each sent only when present. The account number is never logged and is
     * masked in anything Rider_DispatchService echoes back (the log line and the rejection reason).
     */
    public void createDriverProfile(String driverId, String name, String mobile, String email,
                                     String vehicleType, String vehicleNumber, DriverProfileDetails details) {
        createDriverProfile(driverId, name, mobile, email, vehicleType, vehicleNumber, details, null);
    }

    /**
     * As above, for the organization the driver was onboarded into: {@code tenantId} goes in the {@code X-Tenant-Id}
     * header, which Rider_DispatchService honours together with the service token, so the profile is stamped with it.
     * Null or blank sends no header (Dispatch keeps its default).
     */
    public void createDriverProfile(String driverId, String name, String mobile, String email,
                                     String vehicleType, String vehicleNumber, DriverProfileDetails details, String tenantId) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put(DriverProfileConstants.DRIVER_ID, driverId);
        body.put(DriverProfileConstants.NAME, name);
        body.put(DriverProfileConstants.PHONE_NUMBER, mobile);
        body.put(DriverProfileConstants.EMAIL, email);
        body.put(DriverProfileConstants.VEHICLE_TYPE, vehicleType);
        body.put(DriverProfileConstants.VEHICLE_NUMBER, vehicleNumber);
        DriverProfileDetails extra = details != null ? details : DriverProfileDetails.NONE;
        if (extra.dateOfBirth() != null && !extra.dateOfBirth().isBlank()) {
            body.put(DriverProfileConstants.DATE_OF_BIRTH, extra.dateOfBirth());
        }
        String accountNumber = null;
        if (extra.payoutAccount() != null) {
            DriverProfileDetails.PayoutAccount account = extra.payoutAccount();
            accountNumber = account.accountNumber();
            Map<String, Object> payout = new LinkedHashMap<>();
            payout.put(DriverProfileConstants.ACCOUNT_HOLDER_NAME, account.accountHolderName());
            payout.put(DriverProfileConstants.ACCOUNT_NUMBER, account.accountNumber());
            payout.put(DriverProfileConstants.IFSC_CODE,
                    account.ifscCode() != null ? account.ifscCode().toUpperCase(Locale.ROOT) : null);
            if (account.bankName() != null && !account.bankName().isBlank()) {
                payout.put(DriverProfileConstants.BANK_NAME, account.bankName());
            }
            if (account.upiId() != null && !account.upiId().isBlank()) {
                payout.put(DriverProfileConstants.UPI_ID, account.upiId().strip());
            }
            body.put(DriverProfileConstants.PAYOUT_ACCOUNT, payout);
        }
        String upiId = extra.payoutAccount() != null ? extra.payoutAccount().upiId() : null;
        boolean withTenant = tenantId != null && !tenantId.isBlank();
        try {
            drivers.callBlocking(() -> {
                WebClient.RequestBodySpec request = dispatchServiceWebClient.post().uri(DriverProfileConstants.PATH);
                if (withTenant) {
                    request = request.header(OnboardingCommonConstants.TENANT_HEADER, tenantId.strip());
                }
                return request.bodyValue(body).retrieve().toBodilessEntity();
            }, Idempotency.SAFE);
        } catch (WebClientResponseException e) {
            if (alreadyExists(e)) {
                return;
            }
            log.error("Rider_DispatchService profile creation failed for driverId={}: {} {}",
                    driverId, e.getStatusCode(), SecretMasking.mask(SecretMasking.mask(e.getResponseBodyAsString(), accountNumber), upiId));
            throw new ProfileCreationException(driverId,
                    "Account was created but the driver profile was rejected: "
                            + SecretMasking.mask(SecretMasking.mask(summarize(e), accountNumber), upiId));
        } catch (Exception e) {
            log.error("Rider_DispatchService profile creation call failed for driverId={}: {}", driverId, e.getMessage());
            throw new ProfileCreationException(driverId,
                    "Account was created but Rider_DispatchService could not be reached to create the profile.");
        }
    }

    private boolean alreadyExists(WebClientResponseException e) {
        String body = e.getResponseBodyAsString();
        return body != null && body.toLowerCase().contains("already exists");
    }

    /** Turns UAM's validation envelope ({"message":"Validation failed","responseObject":[{"field":
     *  "mobile","message":"..."}]}) into "mobile: ..." -- this text ends up in the submission's
     *  rejectionReason, which the applicant and admins read. Falls back to the raw body. */
    private String summarize(WebClientResponseException e) {
        String body = e.getResponseBodyAsString();
        if (body == null || body.isBlank()) {
            return e.getStatusText();
        }
        try {
            JsonNode root = JSON.readTree(body);
            JsonNode details = root.path("responseObject");
            if (details.isArray() && !details.isEmpty()) {
                StringBuilder sb = new StringBuilder();
                for (JsonNode detail : details) {
                    if (sb.length() > 0) {
                        sb.append("; ");
                    }
                    String field = detail.path("field").asText("");
                    String message = detail.path("message").asText("");
                    sb.append(field.isBlank() ? message : field + ": " + message);
                }
                return sb.toString();
            }
            String message = root.path("message").asText("");
            return message.isBlank() ? body : message;
        } catch (Exception ignored) {
            return body;
        }
    }
}
