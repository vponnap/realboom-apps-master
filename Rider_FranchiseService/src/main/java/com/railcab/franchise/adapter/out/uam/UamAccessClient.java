package com.railcab.franchise.adapter.out.uam;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.franchise.config.UamProperties;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.UamAccess;
import com.railcab.resilient.CorrelationIdPropagation;
import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilientCaller;
import com.railcab.resilient.TenantIdPropagation;

/**
 * {@link UamAccess} over Rider_UAM's internal franchise-access API, through the shared {@link ResilientCaller} (timeout,
 * bulkhead, circuit breaker; retry only for the calls that are safe to repeat). Reads are retried; the writes UAM
 * promises are harmless to repeat (ensure a role, add roles, join) are retried too; creating a login
 * is not. UAM being down surfaces as {@code DownstreamUnavailableException}, never as an empty answer.
 */
@Component
class UamAccessClient implements UamAccess {

    private final WebClient client;
    private final ResilientCaller caller;
    private final ObjectMapper mapper;

    UamAccessClient(WebClient.Builder builder, UamProperties properties, @Qualifier("uamResilientCaller") ResilientCaller caller,
                    ObjectMapper mapper, @Value("${rider.internal.service-token}") String serviceToken) {
        this.client = builder.baseUrl(properties.baseUrl())
                .defaultHeader(UamClientConstants.SERVICE_TOKEN_HEADER, serviceToken)
                .filter(CorrelationIdPropagation.filter())
                .filter(TenantIdPropagation.filter())
                .build();
        this.caller = caller;
        this.mapper = mapper;
    }

    @Override
    public boolean applicationExists(String applicationCode) {
        return get("/applications/{code}/exists", applicationCode).path("exists").asBoolean(false);
    }

    @Override
    public List<String> applicationCodes() {
        List<String> codes = new ArrayList<>();
        get("/applications").path("codes").forEach(code -> codes.add(code.asText()));
        return codes.stream().filter(code -> !code.isBlank()).map(code -> code.trim().toUpperCase(Locale.ROOT)).distinct().sorted().toList();
    }

    @Override
    public Optional<ApplicationInfo> application(String applicationCode) {
        try {
            JsonNode node = get("/applications/{code}", applicationCode);
            if (node.isMissingNode() || node.isNull() || !node.path("found").asBoolean(true)) {
                return Optional.empty();
            }
            return Optional.of(new ApplicationInfo(text(node, "code"), text(node, "name"), text(node, "landingPage"), text(node, "baseUrl")));
        } catch (FranchiseException e) {
            if (e.kind() != FranchiseException.Kind.NOT_FOUND) {
                throw e;
            }
            return Optional.empty();
        }
    }

    @Override
    public Optional<UamUser> userByEmail(String tenantId, String email) {
        return user(get("/users/by-email?email={email}&tenantId={tenant}", email, tenantId));
    }

    @Override
    public Optional<UamUser> user(String tenantId, String userId) {
        return user(get("/users/{id}?tenantId={tenant}", userId, tenantId));
    }

    @Override
    public Map<String, UamUser> users(String tenantId, java.util.Collection<String> userIds) {
        List<String> ids = userIds == null ? List.of() : userIds.stream().filter(id -> id != null && !id.isBlank()).distinct().toList();
        Map<String, UamUser> found = new LinkedHashMap<>();
        // UAM answers at most 100 accounts per call.
        for (int from = 0; from < ids.size(); from += UamClientConstants.USER_BATCH_SIZE) {
            List<String> batch = ids.subList(from, Math.min(ids.size(), from + UamClientConstants.USER_BATCH_SIZE));
            get("/users?tenantId={tenant}&ids={ids}", tenantId, String.join(",", batch)).path("users").forEach(node ->
                    user(node).ifPresent(user -> found.put(user.userId(), user)));
        }
        return found;
    }

    @Override
    public boolean isActiveMember(String tenantId, String userId) {
        return get("/tenants/{tenant}/members/{user}", tenantId, userId).path("active").asBoolean(false);
    }

    @Override
    public void addMember(String tenantId, String userId, String actor) {
        post("/tenants/{tenant}/members", Idempotency.SAFE, body("userId", userId, "actor", actor), tenantId);
    }

    @Override
    public Optional<String> supportEmail(String tenantId) {
        return Optional.ofNullable(text(get("/tenants/{tenant}/support-email", tenantId), "email"));
    }

    @Override
    public Set<String> roleCodes(String tenantId) {
        List<String> codes = new ArrayList<>();
        get("/tenants/{tenant}/role-codes", tenantId).path("codes").forEach(code -> codes.add(code.asText()));
        return codes.stream().map(code -> code.toUpperCase(Locale.ROOT)).collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public boolean emailInUse(String tenantId, String email) {
        return get("/email-in-use?email={email}&tenantId={tenant}", email, tenantId).path("inUse").asBoolean(false);
    }

    @Override
    public void ensureRole(String roleCode, String name, String description, Set<String> privileges) {
        post("/roles/ensure", Idempotency.SAFE, body("roleCode", roleCode, "name", name, "description", description,
                "privileges", privileges.stream().sorted().toList()));
    }

    @Override
    public void addRoles(String tenantId, String userId, Set<String> roleCodes) {
        post("/users/{id}/roles?tenantId={tenant}", Idempotency.SAFE, body("roleCodes", roleCodes.stream().sorted().toList()), userId, tenantId);
    }

    @Override
    public List<String> subscribedApplications(String tenantId) {
        List<String> codes = new ArrayList<>();
        get("/tenants/{tenant}/subscriptions", tenantId).path("codes").forEach(code -> codes.add(code.asText()));
        return codes.stream().filter(code -> !code.isBlank()).map(code -> code.trim().toUpperCase(Locale.ROOT)).distinct().sorted().toList();
    }

    @Override
    public String operatingModel(String tenantId) {
        JsonNode node = exchange(HttpMethod.GET, UamClientConstants.OPERATING_MODEL_PATH, null, Idempotency.SAFE, tenantId);
        return text(node, "model");
    }

    @Override
    public Optional<String> organizationTimeZone(String tenantId) {
        JsonNode node = exchange(HttpMethod.GET, UamClientConstants.OPERATING_MODEL_PATH, null, Idempotency.SAFE, tenantId);
        return Optional.ofNullable(text(node, "timeZone")).filter(zone -> !zone.isBlank());
    }

    @Override
    public SubscriptionStatus subscription(String tenantId, String applicationCode) {
        JsonNode node = get("/tenants/{tenant}/subscriptions/{code}", tenantId, applicationCode);
        return new SubscriptionStatus(node.path("subscribed").asBoolean(false), text(node, "organizationName"), text(node, "applicationName"));
    }

    @Override
    public boolean holdsPrivilege(String tenantId, String userId, String privilege) {
        return get("/tenants/{tenant}/users/{user}/privileges/{privilege}", tenantId, userId, privilege).path("granted").asBoolean(false);
    }

    @Override
    public String createLogin(String tenantId, String email, String name, String phone, List<String> roleCodes) {
        // Not retried: a timeout may already have created the login, and a second one would be a duplicate.
        JsonNode created = post("/tenants/{tenant}/logins", Idempotency.UNSAFE, body("email", email, "name", name, "phone", phone,
                "roleCodes", roleCodes), tenantId);
        String userId = text(created, "userId");
        if (userId == null) {
            throw new IllegalStateException("UAM created a login but did not return its id");
        }
        return userId;
    }

    @Override
    public void deleteLogin(String tenantId, String userId) {
        try {
            exchange(HttpMethod.DELETE, UamClientConstants.BASE_PATH + "/tenants/{tenant}/logins/{id}", null, Idempotency.SAFE, tenantId, userId);
        } catch (FranchiseException e) {
            if (e.kind() != FranchiseException.Kind.NOT_FOUND) {
                throw e;
            }
        }
    }

    // ---- plumbing -------------------------------------------------------------------------------

    private JsonNode get(String path, Object... variables) {
        return exchange(HttpMethod.GET, UamClientConstants.BASE_PATH + path, null, Idempotency.SAFE, variables);
    }

    private JsonNode post(String path, Idempotency idempotency, Map<String, Object> body, Object... variables) {
        return exchange(HttpMethod.POST, UamClientConstants.BASE_PATH + path, body, idempotency, variables);
    }

    private JsonNode exchange(HttpMethod method, String path, Map<String, Object> body, Idempotency idempotency, Object... variables) {
        String payload = body == null ? null : json(body);
        String answer;
        try {
            answer = caller.callBlocking(() -> {
                WebClient.RequestBodySpec request = client.method(method).uri(path, variables);
                WebClient.ResponseSpec response = payload == null ? request.retrieve()
                        : request.contentType(MediaType.APPLICATION_JSON).bodyValue(payload).retrieve();
                return response.bodyToMono(String.class).defaultIfEmpty("");
            }, idempotency);
        } catch (WebClientResponseException e) {
            throw translate(e);
        }
        return answer == null || answer.isBlank() ? mapper.missingNode() : read(answer).path("responseObject");
    }

    /** A 4xx is UAM's real answer: a conflict stays a conflict, a bad request stays one; anything else is our own setup being wrong. */
    private RuntimeException translate(WebClientResponseException e) {
        String message = messageOf(e);
        HttpStatus status = HttpStatus.resolve(e.getStatusCode().value());
        if (status == HttpStatus.CONFLICT) {
            return FranchiseException.conflict(message);
        }
        if (status == HttpStatus.BAD_REQUEST || status == HttpStatus.UNPROCESSABLE_CONTENT) {
            return FranchiseException.invalid(message);
        }
        if (status == HttpStatus.NOT_FOUND) {
            return FranchiseException.notFound(message);
        }
        return new IllegalStateException("UAM refused the franchise-access call with " + e.getStatusCode().value() + ": " + message, e);
    }

    private String messageOf(WebClientResponseException e) {
        try {
            String message = text(read(e.getResponseBodyAsString()), "message");
            return message == null ? e.getStatusText() : message;
        } catch (IllegalStateException unreadable) {
            return e.getStatusText();
        }
    }

    private Optional<UamUser> user(JsonNode node) {
        if (node.isMissingNode() || node.isNull() || !node.path("found").asBoolean(false)) {
            return Optional.empty();
        }
        List<String> roles = new ArrayList<>();
        node.path("roles").forEach(role -> roles.add(role.asText()));
        return Optional.of(new UamUser(text(node, "userId"), text(node, "displayName"), text(node, "email"), List.copyOf(roles)));
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isMissingNode() || value.isNull() || value.asText().isBlank() ? null : value.asText();
    }

    private static Map<String, Object> body(Object... pairs) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            map.put((String) pairs[i], pairs[i + 1]);
        }
        return map;
    }

    private String json(Map<String, Object> body) {
        try {
            return mapper.writeValueAsString(body);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Could not write the request to UAM", e);
        }
    }

    private JsonNode read(String text) {
        try {
            return mapper.readTree(text);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("UAM answered with something that is not JSON", e);
        }
    }
}
