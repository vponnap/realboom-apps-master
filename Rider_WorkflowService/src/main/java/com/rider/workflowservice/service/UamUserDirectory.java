package com.rider.workflowservice.service;

import org.springframework.http.HttpHeaders;
import com.rider.workflowservice.common.CommonConstants;
import com.railcab.phone.PhoneNumbers;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.railcab.resilient.CorrelationIdPropagation;
import com.railcab.resilient.DownstreamUnavailableException;
import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilienceProfile;
import com.railcab.resilient.ResilientCaller;
import com.rider.workflowservice.config.OutboundHttp;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Looks users up in UAM, the one source of truth for who exists. A process definition may only
 * name UAM users (as task assignee, owner or candidate): a free-text name would create tasks
 * nobody can ever see.
 *
 * <p>Calls UAM with a short-lived service token signed with the shared {@code jwt.secret}, the same
 * way Rider_AdminAPI's UamClient does. Every call is a SAFE (read-only) {@link ResilientCaller} call.
 *
 * <p>Failure handling: the methods that decide WHO a task is for or what a person may see
 * ({@link #userIdsWithRole}) throw
 * {@link DownstreamUnavailableException} when UAM cannot answer, instead of returning an empty list that would look
 * like "nobody": callers fail the operation (a 503) or, for background notifications, say so in the log. The
 * existence checks return {@link Lookup#UNAVAILABLE}, and {@link #contactOf} (a nicety for notifications) stays empty.
 */
@Slf4j
@Component
public class UamUserDirectory {

    public enum Lookup { FOUND, NOT_FOUND, UNAVAILABLE }

    private static final Duration TOKEN_TTL = Duration.ofMinutes(2);

    private final WebClient webClient;
    private final String baseUrl;
    private final String jwtSecret;
    private final String serviceSecret;
    private final ResilientCaller caller;

    /** Where UAM's API lives on its host: every UAM endpoint is under this path. */
    static final String UAM_API_PATH = "/api/v1/uam";

    /**
     * UAM is found either at an explicit address ({@code uam.service.url}, a host with or without the
     * {@code /api/v1/uam} path) or, when none is set, by its Eureka name ({@code uam.service.discovery-url}),
     * the same way Rider_OnboardingService finds it. The old default of localhost only ever worked outside Docker.
     */
    public UamUserDirectory(@Value("${uam.service.url:}") String uamUrl,
                            @Value("${uam.service.discovery-url:http://REALBOOM-UAM/api/v1/uam}") String discoveryUrl,
                            @LoadBalanced WebClient.Builder loadBalanced,
                            @Value("${jwt.secret:}") String jwtSecret,
                            @Value("${workflow.http.connect-timeout-ms:3000}") long connectMs,
                            @Value("${workflow.http.response-timeout-ms:10000}") long responseMs,
                            @Value("${workflow.http.uam-call-timeout-ms:5000}") long callTimeoutMs,
                            @Value("${rider.internal.service-token:}") String serviceSecret) {
        boolean explicit = uamUrl != null && !uamUrl.isBlank();
        this.webClient = (explicit ? WebClient.builder() : loadBalanced.clone())
                .clientConnector(OutboundHttp.connector(Duration.ofMillis(connectMs), Duration.ofMillis(responseMs)))
                .filter(CorrelationIdPropagation.filter())
                .baseUrl(baseUrl(uamUrl, discoveryUrl))
                .build();
        this.baseUrl = baseUrl(uamUrl, discoveryUrl);
        this.jwtSecret = jwtSecret;
        this.serviceSecret = serviceSecret == null ? "" : serviceSecret;
        this.caller = new ResilientCaller(CommonConstants.UAM_DOWNSTREAM,
                ResilienceProfile.defaults().withCallTimeout(Duration.ofMillis(callTimeoutMs)));
    }

    /** The explicit address (with {@code /api/v1/uam} added when it names only a host), else the discovery address. */
    static String baseUrl(String explicitUrl, String discoveryUrl) {
        if (explicitUrl == null || explicitUrl.isBlank()) {
            return discoveryUrl;
        }
        String url = explicitUrl.trim().replaceAll("/+$", "");
        return url.contains(UAM_API_PATH) ? url : url + UAM_API_PATH;
    }

    /** One read-only UAM call under the resilience profile (timeout, breaker, retry of transient failures). */
    private <T> T read(Supplier<Mono<T>> call) {
        try {
            return caller.callBlocking(call, Idempotency.SAFE);
        } catch (DownstreamUnavailableException e) {
            // The exception only says FAILED; the cause tells a wrong address or discovery name from a rejected token.
            log.warn("workflow.uam.unavailable baseUrl={} reason={} cause={}", baseUrl, e.reason(), describe(e.getCause()));
            throw e;
        }
    }

    /** An error answer from UAM means it cannot say who the people are. */
    private DownstreamUnavailableException unavailable(WebClientResponseException e) {
        log.warn("workflow.uam.rejected baseUrl={} cause={}", baseUrl, describe(e));
        return new DownstreamUnavailableException(CommonConstants.UAM_DOWNSTREAM, DownstreamUnavailableException.Reason.FAILED, e);
    }

    /** What went wrong, without secrets: the HTTP status when UAM answered, otherwise the exception and its message. */
    static String describe(Throwable cause) {
        if (cause instanceof WebClientResponseException http) {
            int status = http.getStatusCode().value();
            return "HTTP " + status + (status == 401 || status == 403
                    ? " (UAM rejected the call: RIDER_INTERNAL_SERVICE_TOKEN / JWT_SECRET must equal UAM's)" : "");
        }
        return cause == null ? "unknown" : cause.getClass().getSimpleName() + ": " + cause.getMessage();
    }

    /** Whether UAM knows a user with this id. */
    public Lookup lookup(String userId) {
        if (userId == null || userId.isBlank()) {
            return Lookup.NOT_FOUND;
        }
        try {
            return userExists(userId.trim()) ? Lookup.FOUND : Lookup.NOT_FOUND;
        } catch (Exception e) {
            log.warn("UAM user lookup failed for {}: {}", userId, e.getMessage());
            return Lookup.UNAVAILABLE;
        }
    }

    /** True when UAM has the user, false on a 404; any other failure is thrown. */
    private boolean userExists(String userId) {
        try {
            UamResponse response = read(() -> webClient.get().uri("/users/{id}", userId)
                    .header(HttpHeaders.AUTHORIZATION, CommonConstants.BEARER_PREFIX + serviceToken())
                    .retrieve()
                    .bodyToMono(UamResponse.class));
            return response != null && Boolean.TRUE.equals(response.success()) && response.responseObject() != null;
        } catch (WebClientResponseException.NotFound e) {
            return false;
        }
    }

    /** How to reach a person: their name, email and a 10-digit mobile number (null when UAM has none). */
    public record Contact(String userId, String name, String email, String phone) {
    }

    /** The person's contact details, or empty when UAM does not know them or cannot be reached. */
    public java.util.Optional<Contact> contactOf(String userId) {
        if (userId == null || userId.isBlank()) {
            return java.util.Optional.empty();
        }
        try {
            UserResponse response = read(() -> webClient.get().uri("/users/{id}", userId.trim())
                    .header(HttpHeaders.AUTHORIZATION, CommonConstants.BEARER_PREFIX + serviceToken())
                    .retrieve()
                    .bodyToMono(UserResponse.class));
            if (response == null || !Boolean.TRUE.equals(response.success()) || response.responseObject() == null) {
                return java.util.Optional.empty();
            }
            return java.util.Optional.of(toContact(response.responseObject()));
        } catch (Exception e) {
            log.warn("UAM contact lookup failed for {}: {}", userId, e.getMessage());
            return java.util.Optional.empty();
        }
    }

    /**
     * Ids of the users holding a role (first 200).
     *
     * @throws DownstreamUnavailableException when UAM cannot answer: an empty list must mean "nobody holds the role"
     */
    public List<String> userIdsWithRole(String roleCode) {
        if (roleCode == null || roleCode.isBlank()) {
            return List.of();
        }
        try {
            UserPageResponse response = read(() -> webClient.get()
                    .uri(uri -> uri.path("/users").queryParam("roleCode", roleCode.trim()).queryParam("size", 200).build())
                    .header(HttpHeaders.AUTHORIZATION, CommonConstants.BEARER_PREFIX + serviceToken())
                    .retrieve()
                    .bodyToMono(UserPageResponse.class));
            return idsOf(response);
        } catch (WebClientResponseException e) {
            throw unavailable(e);
        }
    }

    private static List<String> idsOf(UserPageResponse response) {
        if (response == null || !Boolean.TRUE.equals(response.success()) || response.responseObject() == null
                || response.responseObject().content() == null) {
            return List.of();
        }
        return response.responseObject().content().stream().map(UserItem::id).filter(java.util.Objects::nonNull).toList();
    }

    static Contact toContact(UserItem user) {
        String name = user.displayName() != null && !user.displayName().isBlank() ? user.displayName() : user.userName();
        return new Contact(user.id(), name, user.email() == null || user.email().isBlank() ? null : user.email().trim(),
                e164Mobile(user.phoneNumber()));
    }

    /**
     * The E.164 number NMS needs for SMS / WhatsApp, built from the country code and number UAM holds, or null when there
     * is none or it is not a valid number. A number without a country code is read as the default region's.
     */
    static String e164Mobile(Phone phone) {
        if (phone == null || phone.number() == null || phone.number().isBlank()) {
            return null;
        }
        String countryCode = phone.countryCode() == null ? "" : phone.countryCode().replaceAll("[^0-9]", "");
        String number = phone.number().trim();
        String candidate = countryCode.isEmpty() ? number : "+" + countryCode + number.replaceAll("[^0-9]", "");
        return PhoneNumbers.toE164(candidate).orElse(null);
    }

    /** Header of UAM's service-only endpoints (see its InternalServiceSecurityConfig). */
    private static final long DEPARTMENT_CACHE_MILLIS = 30_000L;

    private record CachedCodes(long at, List<String> codes) {
    }

    private final ConcurrentHashMap<String, CachedCodes> departmentsOfUser = new ConcurrentHashMap<>();

    /**
     * A department of the organization by its code: whether it exists and the user accounts of everyone in it or below it.
     *
     * @throws DownstreamUnavailableException when UAM cannot answer: an empty list must mean "nobody is in it"
     */
    public DepartmentMembers departmentMembers(String organizationId, String code) {
        if (organizationId == null || organizationId.isBlank() || code == null || code.isBlank()) {
            return new DepartmentMembers(false, List.of());
        }
        try {
            DepartmentResponse response = read(() -> webClient.get()
                    .uri(uri -> uri.path("/internal/org/departments/{code}/members").queryParam(CommonConstants.TENANT_CLAIM, organizationId.trim())
                            .build(code.trim()))
                    .header(CommonConstants.SERVICE_TOKEN_HEADER, serviceSecret)
                    .retrieve()
                    .bodyToMono(DepartmentResponse.class));
            if (response == null || !Boolean.TRUE.equals(response.success()) || response.responseObject() == null) {
                return new DepartmentMembers(false, List.of());
            }
            DepartmentItem item = response.responseObject();
            return new DepartmentMembers(Boolean.TRUE.equals(item.found()),
                    item.userIds() == null ? List.of() : item.userIds());
        } catch (WebClientResponseException e) {
            throw unavailable(e);
        }
    }

    /** Whether the organization has an active department with this code. */
    public Lookup lookupDepartment(String organizationId, String code) {
        try {
            return departmentMembers(organizationId, code).found() ? Lookup.FOUND : Lookup.NOT_FOUND;
        } catch (Exception e) {
            log.warn("UAM department lookup failed for {}/{}: {}", organizationId, code, e.getMessage());
            return Lookup.UNAVAILABLE;
        }
    }

    /**
     * Codes of the departments (and of those above them) the user belongs to in the organization, remembered briefly so a
     * person's every request does not ask UAM again.
     *
     * @throws DownstreamUnavailableException when UAM cannot answer: an empty list must mean "in no department", or the
     *         person would silently lose sight of the tasks offered to their departments
     */
    public List<String> departmentCodesOf(String organizationId, String userId) {
        if (organizationId == null || organizationId.isBlank() || userId == null || userId.isBlank()) {
            return List.of();
        }
        String key = organizationId.trim() + "/" + userId.trim();
        long now = System.currentTimeMillis();
        CachedCodes cached = departmentsOfUser.get(key);
        if (cached != null && now - cached.at() < DEPARTMENT_CACHE_MILLIS) {
            return cached.codes();
        }
        try {
            DepartmentCodesResponse response = read(() -> webClient.get()
                    .uri(uri -> uri.path("/internal/org/users/{userId}/departments").queryParam(CommonConstants.TENANT_CLAIM, organizationId.trim())
                            .build(userId.trim()))
                    .header(CommonConstants.SERVICE_TOKEN_HEADER, serviceSecret)
                    .retrieve()
                    .bodyToMono(DepartmentCodesResponse.class));
            List<String> codes = response != null && Boolean.TRUE.equals(response.success()) && response.responseObject() != null
                    ? response.responseObject() : List.of();
            departmentsOfUser.put(key, new CachedCodes(now, codes));
            return codes;
        } catch (WebClientResponseException e) {
            throw unavailable(e);
        }
    }

    /** A department as UAM answers it. */
    public record DepartmentMembers(boolean found, List<String> userIds) {
    }

    /** Whether UAM has a role with this code. What a task is offered to is a UAM role code. */
    public Lookup lookupRole(String roleCode) {
        if (roleCode == null || roleCode.isBlank()) {
            return Lookup.NOT_FOUND;
        }
        try {
            RolePageResponse response = read(() -> webClient.get()
                    .uri(uri -> uri.path("/roles").queryParam("code", roleCode.trim()).queryParam("size", 1).build())
                    .header(HttpHeaders.AUTHORIZATION, CommonConstants.BEARER_PREFIX + serviceToken())
                    .retrieve()
                    .bodyToMono(RolePageResponse.class));
            boolean found = response != null && Boolean.TRUE.equals(response.success())
                    && response.responseObject() != null && response.responseObject().content() != null
                    && !response.responseObject().content().isEmpty();
            return found ? Lookup.FOUND : Lookup.NOT_FOUND;
        } catch (Exception e) {
            log.warn("UAM role lookup failed for {}: {}", roleCode, e.getMessage());
            return Lookup.UNAVAILABLE;
        }
    }

    /** A new short-lived token for every call (see {@link #TOKEN_TTL}), so one never expires under a long-running service. */
    private String serviceToken() {
        Key key = Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
        Instant now = Instant.now();
        return Jwts.builder()
                .setSubject("workflow-service")
                .claim(CommonConstants.ROLES_CLAIM, List.of(CommonConstants.SUPER_ADMIN_ROLE))
                .setIssuedAt(Date.from(now))
                .setExpiration(Date.from(now.plus(TOKEN_TTL)))
                .signWith(key, SignatureAlgorithm.HS256)
                .compact();
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Phone(String countryCode, String number) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record UserItem(String id, String userName, String displayName, String email, Phone phoneNumber) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record UserResponse(Boolean success, UserItem responseObject) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record UserPage(List<UserItem> content) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record UserPageResponse(Boolean success, UserPage responseObject) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record DepartmentItem(Boolean found, List<String> userIds) {
    }

    private record DepartmentResponse(Boolean success, DepartmentItem responseObject) {
    }

    private record DepartmentCodesResponse(Boolean success, List<String> responseObject) {
    }

    private record RolePageResponse(Boolean success, RolePage responseObject) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record RolePage(List<Object> content) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record UamResponse(Boolean success, String message, Object responseObject) {
    }
}
