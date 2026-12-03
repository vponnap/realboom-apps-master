package com.railcab.wallet.adapter.out.uam;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.resilient.DownstreamUnavailableException;
import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilientCaller;
import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import com.railcab.wallet.domain.model.DirectoryUser;
import com.railcab.wallet.domain.port.UserDirectory;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

import static com.railcab.wallet.adapter.out.uam.UamClientConstants.*;

/**
 * {@link UserDirectory} backed by Rider_UAM. Rider_UAM has no internal user-lookup endpoint (its only
 * {@code /internal/**} endpoint provisions users), so this client uses the regular user endpoints that other services
 * already use for lookups (as Rider_TrainService does): {@code GET /api/v1/uam/users/batch?ids=},
 * {@code GET /api/v1/uam/users/by-phone/{phone}}, {@code GET /api/v1/uam/users?search=} and
 * {@code GET /api/v1/uam/application-access/users/{id}/effective}. Each call carries a freshly signed two-minute JWT
 * (subject {@code wallet-service}, no roles) plus the shared service token header, goes through a
 * {@link ResilientCaller} (timeout, bulkhead, breaker, retry: all calls are GETs) and is made before any posting
 * transaction opens. An outage surfaces as DOWNSTREAM_UNAVAILABLE (503), never as "not found". Phones and emails
 * are masked before they are returned or logged.
 */
public class UamUserDirectoryClient implements UserDirectory {

    private static final Logger log = LoggerFactory.getLogger(UamUserDirectoryClient.class);

    private final WebClient uam;
    private final ResilientCaller caller;
    private final SecretKey key;
    private final String serviceToken;
    private final ObjectMapper json;
    private final Clock clock;

    /**
     * @param uam          client with the UAM base URL, or null when none is configured (every call then answers 503)
     * @param caller       resilience wrapper
     * @param jwtSecret    HMAC secret shared with UAM
     * @param serviceToken shared service token (sent as {@code X-Rider-Service-Token})
     * @param json         JSON reader
     * @param clock        time source of the token
     */
    public UamUserDirectoryClient(WebClient uam, ResilientCaller caller, String jwtSecret, String serviceToken,
                                  ObjectMapper json, Clock clock) {
        this.uam = uam;
        this.caller = caller;
        this.key = Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
        this.serviceToken = serviceToken;
        this.json = json;
        this.clock = clock;
    }

    @Override
    public boolean exists(String userId) {
        JsonNode list = responseObject(get(c -> c.get()
                .uri(u -> u.path(BATCH_PATH).queryParam(IDS_PARAM, userId).build())));
        if (list.isArray()) {
            for (JsonNode user : list) {
                if (userId.equals(text(user, ID))) {
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    public List<com.railcab.wallet.domain.model.TeamNode> teamTree(String tenantId, String managerUserId) {
        if (tenantId == null || tenantId.isBlank()) {
            return List.of();
        }
        JsonNode tree = responseObject(get(c -> c.get()
                .uri(u -> u.path(TEAM_TREE_PATH).queryParam(TENANT_PARAM, tenantId).build(managerUserId))));
        List<com.railcab.wallet.domain.model.TeamNode> nodes = new ArrayList<>();
        if (tree.isArray()) {
            for (JsonNode node : tree) {
                String id = text(node, USER_ID);
                if (id != null) {
                    nodes.add(new com.railcab.wallet.domain.model.TeamNode(id, text(node, FULL_NAME), text(node, MANAGER_USER_ID)));
                }
            }
        }
        return nodes;
    }

    @Override
    public List<com.railcab.wallet.domain.model.TeamMember> directReports(String tenantId, String managerUserId) {
        if (tenantId == null || tenantId.isBlank()) {
            return List.of();
        }
        JsonNode team = responseObject(get(c -> c.get()
                .uri(u -> u.path(TEAM_PATH).queryParam(TENANT_PARAM, tenantId).build(managerUserId))));
        List<com.railcab.wallet.domain.model.TeamMember> members = new ArrayList<>();
        if (team.isArray()) {
            for (JsonNode member : team) {
                String id = text(member, USER_ID);
                if (id != null) {
                    members.add(new com.railcab.wallet.domain.model.TeamMember(id, text(member, FULL_NAME)));
                }
            }
        }
        return members;
    }

    @Override
    public List<com.railcab.wallet.domain.model.DepartmentHead> departmentHeads(String tenantId) {
        if (tenantId == null || tenantId.isBlank()) {
            return List.of();
        }
        JsonNode heads = responseObject(get(c -> c.get()
                .uri(u -> u.path(DEPARTMENT_HEADS_PATH).queryParam(TENANT_PARAM, tenantId).build())));
        List<com.railcab.wallet.domain.model.DepartmentHead> found = new ArrayList<>();
        if (heads.isArray()) {
            for (JsonNode head : heads) {
                String userId = text(head, HEAD_USER_ID);
                if (userId != null) {
                    found.add(new com.railcab.wallet.domain.model.DepartmentHead(text(head, UNIT_ID), text(head, UNIT_CODE),
                            text(head, UNIT_NAME), userId, text(head, HEAD_NAME)));
                }
            }
        }
        return found;
    }

    @Override
    public List<com.railcab.wallet.domain.model.DirectoryApplication> applications(String tenantId) {
        JsonNode result = responseObject(get(c -> c.get()
                .uri(u -> u.path(APPLICATIONS_PATH).queryParam(SIZE_PARAM, APPLICATIONS_PAGE_SIZE).build()), tenantId));
        JsonNode items = result.isArray() ? result : result.path(CONTENT);
        List<com.railcab.wallet.domain.model.DirectoryApplication> found = new ArrayList<>();
        for (JsonNode app : items) {
            String code = text(app, APP_CODE);
            // An application switched off in UAM cannot be configured here; one with no flag is treated as on.
            if (code != null && !app.path(APP_ACTIVE).asText("true").equalsIgnoreCase("false")) {
                String name = text(app, APP_NAME);
                found.add(new com.railcab.wallet.domain.model.DirectoryApplication(code, name != null ? name : code));
            }
        }
        return found;
    }

    @Override
    public java.util.Set<String> notInOrganization(String tenantId, java.util.Collection<String> userIds) {
        java.util.Set<String> wanted = new java.util.LinkedHashSet<>();
        if (userIds != null) {
            userIds.stream().filter(java.util.Objects::nonNull).forEach(wanted::add);
        }
        if (wanted.isEmpty()) {
            return wanted;
        }
        if (tenantId == null || tenantId.isBlank()) {
            return wanted;
        }
        JsonNode members = responseObject(get(c -> c.get().uri(u -> u.path(ACTIVE_MEMBERS_PATH)
                .queryParam(TENANT_PARAM, tenantId).queryParam(IDS_QUERY, String.join(",", wanted)).build())));
        java.util.Set<String> outside = new java.util.LinkedHashSet<>(wanted);
        if (members.isArray()) {
            members.forEach(m -> outside.remove(m.asText()));
        }
        return outside;
    }

    @Override
    public java.util.Map<String, String> names(java.util.Collection<String> userIds) {
        java.util.Map<String, String> names = new java.util.LinkedHashMap<>();
        if (userIds == null || userIds.isEmpty()) {
            return names;
        }
        List<String> ids = userIds.stream().filter(java.util.Objects::nonNull).distinct().limit(MAX_NAMES).toList();
        JsonNode list = responseObject(get(c -> c.get()
                .uri(u -> u.path(BATCH_PATH).queryParam(IDS_PARAM, ids).build())));
        if (list.isArray()) {
            for (JsonNode user : list) {
                String id = text(user, ID);
                String name = text(user, DISPLAY_NAME) != null ? text(user, DISPLAY_NAME) : text(user, USER_NAME);
                if (id != null && name != null) {
                    names.put(id, name);
                }
            }
        }
        return names;
    }

    @Override
    public List<DirectoryUser> lookup(String query, int maxResults) {
        List<JsonNode> found = new ArrayList<>();
        if (query.contains(EMAIL_MARK)) {
            JsonNode result = responseObject(get(c -> c.get()
                    .uri(u -> u.path(SEARCH_PATH).queryParam(SEARCH_PARAM, query).queryParam(SIZE_PARAM, maxResults)
                            .build())));
            JsonNode users = result.isArray() ? result : result.path(CONTENT);
            for (JsonNode user : users) {
                String email = text(user, EMAIL);
                if (email != null && email.toLowerCase(Locale.ROOT).equals(query.toLowerCase(Locale.ROOT))) {
                    found.add(user);
                }
            }
        } else {
            String phone = query.replaceAll("[\\s-]", "");
            JsonNode user = responseObject(get(c -> c.get().uri(BY_PHONE_PATH, phone)));
            if (user.isObject() && text(user, ID) != null) {
                found.add(user);
            }
        }
        List<DirectoryUser> result = new ArrayList<>();
        for (JsonNode user : found.subList(0, Math.min(found.size(), maxResults))) {
            String id = text(user, ID);
            String name = text(user, DISPLAY_NAME) != null ? text(user, DISPLAY_NAME) : text(user, USER_NAME);
            result.add(new DirectoryUser(id, name, ContactMasking.phone(text(user.path(PHONE), PHONE_NUMBER)),
                    ContactMasking.email(text(user, EMAIL)), apps(id)));
        }
        log.debug("wallet.uam.lookup query={} results={}", ContactMasking.query(query), result.size());
        return result;
    }

    private List<String> apps(String userId) {
        JsonNode codes = responseObject(get(c -> c.get().uri(EFFECTIVE_APPS_PATH, userId))).path(APPLICATION_CODES);
        List<String> apps = new ArrayList<>();
        if (codes.isArray()) {
            codes.forEach(c -> apps.add(c.asText()));
        }
        return apps;
    }

    private String get(Function<WebClient, WebClient.RequestHeadersSpec<?>> request) {
        return get(request, null);
    }

    /** Same as {@link #get(Function)}, with the organization the call works in carried in the token (null = none). */
    private String get(Function<WebClient, WebClient.RequestHeadersSpec<?>> request, String tenantId) {
        if (uam == null) {
            throw new WalletDomainException(WalletErrorCode.DOWNSTREAM_UNAVAILABLE,
                    "The user directory is not configured");
        }
        try {
            return caller.callBlocking(() -> request.apply(uam)
                    .header(AUTHORIZATION, BEARER + token(tenantId))
                    .header(SERVICE_TOKEN_HEADER, serviceToken)
                    .retrieve()
                    .bodyToMono(String.class)
                    .defaultIfEmpty(""), Idempotency.SAFE);
        } catch (DownstreamUnavailableException e) {
            log.warn("wallet.uam.unavailable reason={}", e.reason());
            throw unavailable(e);
        } catch (WebClientResponseException e) {
            // UAM answered, but not with data we can use (auth or contract problem): still not "customer not found"
            log.warn("wallet.uam.rejected status={}", e.getStatusCode().value());
            throw unavailable(e);
        }
    }

    private JsonNode responseObject(String body) {
        if (body == null || body.isBlank()) {
            return json.nullNode();
        }
        try {
            return json.readTree(body).path(RESPONSE_OBJECT);
        } catch (JsonProcessingException e) {
            log.warn("wallet.uam.unreadable reason={}", e.getClass().getSimpleName());
            throw unavailable(e);
        }
    }

    private String token(String tenantId) {
        Instant now = clock.instant();
        var token = Jwts.builder().subject(TOKEN_SUBJECT).issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(TOKEN_TTL)));
        if (tenantId != null && !tenantId.isBlank()) {
            token.claim(TENANT_CLAIM, tenantId);
        }
        return token.signWith(key).compact();
    }

    private static String text(JsonNode node, String field) {
        JsonNode v = node == null ? null : node.get(field);
        return v == null || v.isNull() || v.asText().isBlank() ? null : v.asText();
    }

    private static WalletDomainException unavailable(Throwable cause) {
        return new WalletDomainException(WalletErrorCode.DOWNSTREAM_UNAVAILABLE,
                "The user directory is unavailable, please try again", cause);
    }
}
