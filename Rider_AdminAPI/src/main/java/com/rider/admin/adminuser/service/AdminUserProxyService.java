package com.rider.admin.adminuser.service;

import com.rider.admin.integration.IntegrationConstants;
import com.rider.admin.shared.security.SecurityConstants;
import org.springframework.http.HttpHeaders;
import com.railcab.phone.PhoneNumbers;
import com.fasterxml.jackson.databind.JsonNode;
import com.rider.admin.adminuser.dto.AdminUserRecord;
import com.rider.admin.adminuser.dto.AdminUserUpsertRequest;
import com.rider.admin.adminuser.model.AdminUserOverlay;
import com.rider.admin.adminuser.repository.AdminUserOverlayRepository;
import com.rider.admin.audit.service.AuditService;
import com.railcab.resilient.ResilientCaller;
import com.rider.admin.integration.InternalApiErrors;
import com.rider.admin.integration.resilience.DownstreamDefaults;
import com.rider.admin.integration.resilience.ResilientCallers;
import com.rider.admin.integration.uam.UamServiceTokenProvider;
import com.rider.admin.shared.dto.PageResponse;
import com.rider.admin.shared.exception.riderException;
import com.rider.admin.shared.security.AuthContext;
import com.rider.admin.shared.time.TolerantTimestamps;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.StreamSupport;

/**
 * Admin-panel user account CRUD, proxied to Rider_UAM's own UserController (/api/v1/uam/users) --
 * UAM owns identity/credentials/roles for every account on the platform (AdminAPI's own admin
 * login was removed, see JwtTokenService's class javadoc), so this is a thin translation layer,
 * not a second source of truth. Permission ids / TOTP-enabled / force-password-change have no
 * field on UAM's UpsertUserRequest, so those live in a small AdminAPI-local overlay keyed by the
 * UAM user id (see AdminUserOverlay) instead.
 */
@Service
public class AdminUserProxyService {


    private final WebClient uamWebClient;
    private final UamServiceTokenProvider tokenProvider;
    private final AdminUserOverlayRepository overlayRepository;
    private final AuditService auditService;
    private final ResilientCaller caller;
    private final ZoneId uamSourceZone;

    /**
     * Reads (GET) go through the shared {@link ResilientCaller} with retry; create/update/toggle/delete carry no
     * idempotency key, so they are sent once (timeout, breaker and bulkhead still apply) and are never retried.
     * UAM giving no answer is a 503.
     */
    public AdminUserProxyService(@Qualifier("uamWebClient") WebClient uamWebClient,
                                 UamServiceTokenProvider tokenProvider,
                                 AdminUserOverlayRepository overlayRepository,
                                 AuditService auditService,
                                 ResilientCallers callers,
                                 @Qualifier("uamSourceZone") ZoneId uamSourceZone) {
        this.uamSourceZone = uamSourceZone;
        this.uamWebClient = uamWebClient;
        this.tokenProvider = tokenProvider;
        this.overlayRepository = overlayRepository;
        this.auditService = auditService;
        this.caller = callers.get(DownstreamDefaults.UAM);
    }

    public PageResponse<AdminUserRecord> list(int page, int size) {
        JsonNode body = InternalApiErrors.get(IntegrationConstants.UAM_SERVICE, caller, () -> uamWebClient.get()
                .uri(b -> b.path(IntegrationConstants.UAM_USERS_PATH).queryParam("page", page).queryParam("size", size).build())
                .header(HttpHeaders.AUTHORIZATION, SecurityConstants.BEARER_PREFIX + tokenProvider.mintServiceToken())
                .retrieve().bodyToMono(JsonNode.class));

        JsonNode page_ = responseObject(body);
        List<JsonNode> userNodes = new ArrayList<>();
        page_.path("content").forEach(userNodes::add);

        List<String> ids = userNodes.stream().map(n -> n.path("id").asText(null)).filter(java.util.Objects::nonNull).toList();
        Map<String, AdminUserOverlay> overlays = overlayRepository.findByIds(ids);

        List<AdminUserRecord> records = userNodes.stream()
                .map(n -> toRecord(n, overlays.get(n.path("id").asText(null))))
                .toList();

        int totalElements = page_.path("totalElements").asInt(records.size());
        var pageable = PageRequest.of(page_.path("number").asInt(page), Math.max(1, page_.path("size").asInt(size)));
        return PageResponse.of(new PageImpl<>(records, pageable, totalElements));
    }

    public AdminUserRecord get(String id) {
        JsonNode body = InternalApiErrors.get(IntegrationConstants.UAM_SERVICE, caller, () -> uamWebClient.get()
                .uri(IntegrationConstants.UAM_USER_PATH, id)
                .header(HttpHeaders.AUTHORIZATION, SecurityConstants.BEARER_PREFIX + tokenProvider.mintServiceToken())
                .retrieve().bodyToMono(JsonNode.class));
        JsonNode user = responseObject(body);
        return toRecord(user, overlayRepository.findByIdOrDefault(id));
    }

    public AdminUserRecord create(AdminUserUpsertRequest req, AuthContext auth) {
        String phoneE164 = PhoneNumbers.toE164(req.getPhone())
                .orElseThrow(() -> riderException.badRequest("A valid phone number is required"));
        String username = deriveUsername(req.getEmail());

        Map<String, Object> upsert = new LinkedHashMap<>();
        upsert.put("username", username);
        upsert.put("password", req.getHashedPassword());
        upsert.put("fullName", req.getFullName());
        upsert.put("userType", "ADMIN");
        upsert.put("email", req.getEmail());
        upsert.put("phoneNumber", phoneE164);
        upsert.put("roles", List.of(req.getRole()));
        upsert.put("status", "ACTIVE");

        JsonNode body = InternalApiErrors.post(IntegrationConstants.UAM_SERVICE, caller, () -> uamWebClient.post()
                .uri(IntegrationConstants.UAM_USERS_PATH)
                .header(HttpHeaders.AUTHORIZATION, SecurityConstants.BEARER_PREFIX + tokenProvider.mintServiceToken())
                .bodyValue(Map.of(IntegrationConstants.REQUEST_OBJECT, upsert))
                .retrieve().bodyToMono(JsonNode.class));
        JsonNode user = responseObject(body);
        String newId = user.path("id").asText();

        AdminUserOverlay overlay = new AdminUserOverlay();
        overlay.setId(newId);
        overlay.setPermissions(req.getPermissions() != null ? req.getPermissions() : List.of());
        overlay.setForcePasswordChange(true);
        overlayRepository.save(overlay);

        auditService.log(auth.getUserId(), auth.getRole(), "adminuser.create", "AdminUser", newId,
                null, null, true, null, null, null);
        return toRecord(user, overlay);
    }

    public AdminUserRecord update(String id, AdminUserUpsertRequest req, AuthContext auth) {
        JsonNode currentBody = InternalApiErrors.get(IntegrationConstants.UAM_SERVICE, caller, () -> uamWebClient.get()
                .uri(IntegrationConstants.UAM_USER_PATH, id)
                .header(HttpHeaders.AUTHORIZATION, SecurityConstants.BEARER_PREFIX + tokenProvider.mintServiceToken())
                .retrieve().bodyToMono(JsonNode.class));
        JsonNode current = responseObject(currentBody);

        Map<String, Object> upsert = new LinkedHashMap<>();
        upsert.put("username", current.path("userName").asText());
        upsert.put("password", null);
        upsert.put("fullName", req.getFullName());
        upsert.put("userType", "ADMIN");
        upsert.put("email", req.getEmail());
        upsert.put("phoneNumber", existingPhone(current));
        upsert.put("roles", List.of(req.getRole()));
        upsert.put("status", current.path("status").asText("ACTIVE"));

        JsonNode body = InternalApiErrors.post(IntegrationConstants.UAM_SERVICE, caller, () -> uamWebClient.put()
                .uri(IntegrationConstants.UAM_USER_PATH, id)
                .header(HttpHeaders.AUTHORIZATION, SecurityConstants.BEARER_PREFIX + tokenProvider.mintServiceToken())
                .bodyValue(Map.of(IntegrationConstants.REQUEST_OBJECT, upsert))
                .retrieve().bodyToMono(JsonNode.class));
        JsonNode user = responseObject(body);

        AdminUserOverlay overlay = overlayRepository.findByIdOrDefault(id);
        overlay.setPermissions(req.getPermissions() != null ? req.getPermissions() : overlay.getPermissions());
        overlayRepository.save(overlay);

        auditService.log(auth.getUserId(), auth.getRole(), "adminuser.update", "AdminUser", id,
                null, null, true, null, null, null);
        return toRecord(user, overlay);
    }

    public AdminUserRecord toggleStatus(String id, AuthContext auth) {
        JsonNode currentBody = InternalApiErrors.get(IntegrationConstants.UAM_SERVICE, caller, () -> uamWebClient.get()
                .uri(IntegrationConstants.UAM_USER_PATH, id)
                .header(HttpHeaders.AUTHORIZATION, SecurityConstants.BEARER_PREFIX + tokenProvider.mintServiceToken())
                .retrieve().bodyToMono(JsonNode.class));
        boolean currentlyActive = responseObject(currentBody).path("active").asBoolean(true);
        String newStatus = currentlyActive ? "INACTIVE" : "ACTIVE";

        JsonNode body = InternalApiErrors.post(IntegrationConstants.UAM_SERVICE, caller, () -> uamWebClient.patch()
                .uri(b -> b.path(IntegrationConstants.UAM_USER_STATUS_PATH).queryParam("status", newStatus).build(id))
                .header(HttpHeaders.AUTHORIZATION, SecurityConstants.BEARER_PREFIX + tokenProvider.mintServiceToken())
                .retrieve().bodyToMono(JsonNode.class));
        JsonNode user = responseObject(body);

        auditService.log(auth.getUserId(), auth.getRole(), "adminuser.toggle-status", "AdminUser", id,
                null, null, true, null, null, null);
        return toRecord(user, overlayRepository.findByIdOrDefault(id));
    }

    public void delete(String id, AuthContext auth) {
        InternalApiErrors.post(IntegrationConstants.UAM_SERVICE, caller, () -> uamWebClient.delete()
                .uri(IntegrationConstants.UAM_USER_PATH, id)
                .header(HttpHeaders.AUTHORIZATION, SecurityConstants.BEARER_PREFIX + tokenProvider.mintServiceToken())
                .retrieve().toBodilessEntity());
        overlayRepository.deleteById(id);

        auditService.log(auth.getUserId(), auth.getRole(), "adminuser.delete", "AdminUser", id,
                null, null, true, null, null, null);
    }

    // ── Helpers ──────────────────────────────────────────────────────────────

    private JsonNode responseObject(JsonNode body) {
        if (body == null || !body.path("success").asBoolean(false)) {
            throw new riderException(
                    body != null ? body.path("message").asText("UAM request failed") : "UAM request failed",
                    org.springframework.http.HttpStatus.BAD_GATEWAY);
        }
        return body.path(IntegrationConstants.RESPONSE_OBJECT);
    }

    private String deriveUsername(String email) {
        String local = email != null && email.contains("@") ? email.substring(0, email.indexOf('@')) : email;
        String cleaned = local == null ? "" : local.replaceAll("[^a-zA-Z0-9._-]", "");
        String padded = cleaned.length() >= 4 ? cleaned : (cleaned + "user0000");
        return padded.length() > 50 ? padded.substring(0, 50) : padded;
    }

    private AdminUserRecord toRecord(JsonNode user, AdminUserOverlay overlay) {
        AdminUserRecord r = new AdminUserRecord();
        r.setId(user.path("id").asText(null));
        r.setFullName(fullName(user.path("fullName")));
        r.setEmail(user.path("email").asText(null));
        List<String> roles = StreamSupport.stream(user.path("roles").spliterator(), false)
                .map(JsonNode::asText).toList();
        r.setRole(roles.isEmpty() ? null : roles.get(0));
        r.setActive(user.path("active").asBoolean(true));
        r.setPermissions(overlay != null ? overlay.getPermissions() : List.of());
        r.setTotpEnabled(overlay != null && overlay.isTotpEnabled());
        r.setForcePasswordChange(overlay != null && overlay.isForcePasswordChange());
        String createdAt = user.path("audit").path("createdAt").asText(null);
        r.setCreatedAt(parseInstant(createdAt));
        return r;
    }

    private String fullName(JsonNode fullNameNode) {
        if (fullNameNode == null || fullNameNode.isMissingNode() || fullNameNode.isNull()) {
            return null;
        }
        String first = fullNameNode.path("firstName").asText("");
        String middle = fullNameNode.path("middleName").asText("");
        String last = fullNameNode.path("lastName").asText("");
        return (first + " " + middle + " " + last).replaceAll("\\s+", " ").trim();
    }

    private Instant parseInstant(String value) {
        // UAM sends zone-less text: read it in railcab.time.uam-source-zone; Z/offset text is the instant it states.
        return TolerantTimestamps.toInstant(value, uamSourceZone);
    }

    /**
     * The user's current phone in E.164, rebuilt from the country code and number UAM holds so an update never drops a
     * non-Indian country code. Falls back to the bare number when it cannot be parsed.
     */
    static String existingPhone(JsonNode user) {
        JsonNode phone = user.path("phoneNumber");
        String number = phone.path("number").asText(null);
        if (number == null || number.isBlank()) {
            return number;
        }
        String countryCode = phone.path("countryCode").asText("").replaceAll("[^0-9]", "");
        String candidate = countryCode.isEmpty() ? number : "+" + countryCode + number.replaceAll("[^0-9]", "");
        return PhoneNumbers.toE164(candidate).orElse(number);
    }
}
