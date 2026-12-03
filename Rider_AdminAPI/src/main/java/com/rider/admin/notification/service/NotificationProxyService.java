package com.rider.admin.notification.service;

import com.rider.admin.notification.NotificationConstants;
import com.rider.admin.integration.IntegrationConstants;
import com.rider.admin.shared.security.SecurityConstants;
import org.springframework.http.HttpHeaders;
import com.fasterxml.jackson.databind.JsonNode;
import com.railcab.resilient.ResilientCaller;
import com.rider.admin.integration.InternalApiErrors;
import com.rider.admin.integration.resilience.DownstreamDefaults;
import com.rider.admin.integration.resilience.ResilientCallers;
import com.rider.admin.integration.uam.UamServiceTokenProvider;
import com.rider.admin.notification.dto.BroadcastRecord;
import com.rider.admin.notification.dto.BroadcastSendRequest;
import com.rider.admin.shared.dto.PageResponse;
import com.rider.admin.shared.exception.riderException;
import com.rider.admin.shared.time.TolerantTimestamps;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Admin broadcast-notification proxy. Rider_NMS already owns a fuller broadcast/template system
 * (BroadcastController, TemplateController) than AdminAPI had before its own NotificationController
 * was deleted -- this is a thin translation layer, not a new implementation. "ADMIN_BROADCAST" is
 * the fixed event key this screen renders through (see NMS's EventAttributesConfig/Broadcast.java),
 * with free-text title/message passed as {{title}}/{{message}} template variables; a
 * NotificationTemplate must exist for ADMIN_BROADCAST x each channel in Rider_NMS before send()
 * will actually dispatch -- create them via this proxy's own templates() endpoints first.
 */
@Service
public class NotificationProxyService {


    private final WebClient nmsWebClient;
    private final UamServiceTokenProvider tokenProvider;
    private final ResilientCaller caller;
    private final Clock legacyClock;

    public NotificationProxyService(@Qualifier("nmsWebClient") WebClient nmsWebClient,
                                     UamServiceTokenProvider tokenProvider,
                                     ResilientCallers callers,
                                     Clock legacyClock) {
        this.legacyClock = legacyClock;
        this.nmsWebClient = nmsWebClient;
        this.tokenProvider = tokenProvider;
        this.caller = callers.get(DownstreamDefaults.NMS);
    }

    public PageResponse<BroadcastRecord> list(int page, int size) {
        JsonNode body = InternalApiErrors.get(IntegrationConstants.NMS_SERVICE, caller, () -> nmsWebClient.get()
                .uri(b -> b.path(IntegrationConstants.NMS_BROADCASTS_PATH).queryParam("page", page).queryParam("size", size).build())
                .header(HttpHeaders.AUTHORIZATION, SecurityConstants.BEARER_PREFIX + tokenProvider.mintServiceToken())
                .retrieve().bodyToMono(JsonNode.class));

        JsonNode pageNode = responseObject(body);
        List<BroadcastRecord> records = new ArrayList<>();
        pageNode.path("content").forEach(n -> records.add(toRecord(n)));

        int totalElements = pageNode.path("totalElements").asInt(records.size());
        var pageable = PageRequest.of(pageNode.path("number").asInt(page), Math.max(1, pageNode.path("size").asInt(size)));
        return PageResponse.of(new PageImpl<>(records, pageable, totalElements));
    }

    public BroadcastRecord byId(String id) {
        JsonNode body = InternalApiErrors.get(IntegrationConstants.NMS_SERVICE, caller, () -> nmsWebClient.get()
                .uri(IntegrationConstants.NMS_BROADCAST_PATH, id)
                .header(HttpHeaders.AUTHORIZATION, SecurityConstants.BEARER_PREFIX + tokenProvider.mintServiceToken())
                .retrieve().bodyToMono(JsonNode.class));
        return toRecord(responseObject(body));
    }

    public BroadcastRecord send(BroadcastSendRequest req) {
        if ("VENDORS".equalsIgnoreCase(req.getTargetAudience())) {
            throw riderException.badRequest("VENDORS targeting is not yet supported (no such audience segment exists)");
        }
        String segment = mapSegment(req.getTargetAudience());
        List<String> channels = (req.getChannels() == null ? List.<String>of() : req.getChannels()).stream()
                .map(this::mapChannel).toList();
        if (channels.isEmpty()) {
            throw riderException.badRequest("At least one channel is required");
        }

        Map<String, Object> createRequest = new LinkedHashMap<>();
        createRequest.put("title", req.getTitle());
        createRequest.put("event", NotificationConstants.ADMIN_BROADCAST_EVENT);
        createRequest.put("variables", Map.of("title", nullToEmpty(req.getTitle()), "message", nullToEmpty(req.getMessage())));
        createRequest.put("segment", segment);
        createRequest.put("channels", channels);
        if (req.getScheduledAt() != null) {
            createRequest.put("scheduledAt", LocalDateTime.ofInstant(req.getScheduledAt(), legacyClock.getZone()).toString());
        }

        JsonNode body = InternalApiErrors.post(IntegrationConstants.NMS_SERVICE, caller, () -> nmsWebClient.post()
                .uri(IntegrationConstants.NMS_BROADCASTS_PATH)
                .header(HttpHeaders.AUTHORIZATION, SecurityConstants.BEARER_PREFIX + tokenProvider.mintServiceToken())
                .bodyValue(Map.of(IntegrationConstants.REQUEST_OBJECT, createRequest))
                .retrieve().bodyToMono(JsonNode.class));
        return toRecord(responseObject(body));
    }

    public void cancel(String id) {
        InternalApiErrors.post(IntegrationConstants.NMS_SERVICE, caller, () -> nmsWebClient.patch()
                .uri(IntegrationConstants.NMS_BROADCAST_CANCEL_PATH, id)
                .header(HttpHeaders.AUTHORIZATION, SecurityConstants.BEARER_PREFIX + tokenProvider.mintServiceToken())
                .retrieve().toBodilessEntity());
    }

    public List<Map<String, Object>> listTemplates() {
        JsonNode body = InternalApiErrors.get(IntegrationConstants.NMS_SERVICE, caller, () -> nmsWebClient.get()
                .uri(b -> b.path(IntegrationConstants.NMS_TEMPLATES_PATH).queryParam("page", 0).queryParam("size", 100).build())
                .header(HttpHeaders.AUTHORIZATION, SecurityConstants.BEARER_PREFIX + tokenProvider.mintServiceToken())
                .retrieve().bodyToMono(JsonNode.class));
        List<Map<String, Object>> templates = new ArrayList<>();
        responseObject(body).path("content").forEach(n -> templates.add(toTemplateMap(n)));
        return templates;
    }

    public Map<String, Object> createTemplate(Map<String, Object> req) {
        String channel = mapChannel(String.valueOf(req.getOrDefault("channel", "PUSH")));
        String plainBody = String.valueOf(req.getOrDefault("body", ""));

        Map<String, Object> template = new LinkedHashMap<>();
        template.put("event", NotificationConstants.ADMIN_BROADCAST_EVENT);
        template.put("channel", channel);
        template.put("name", req.get("name"));
        template.put("subject", req.get("subject"));
        template.put("body", Base64.getEncoder().encodeToString(plainBody.getBytes(StandardCharsets.UTF_8)));

        JsonNode body = InternalApiErrors.post(IntegrationConstants.NMS_SERVICE, caller, () -> nmsWebClient.post()
                .uri(IntegrationConstants.NMS_TEMPLATES_PATH)
                .header(HttpHeaders.AUTHORIZATION, SecurityConstants.BEARER_PREFIX + tokenProvider.mintServiceToken())
                .bodyValue(Map.of(IntegrationConstants.REQUEST_OBJECT, template))
                .retrieve().bodyToMono(JsonNode.class));
        return toTemplateMap(responseObject(body));
    }

    // ── Helpers ──────────────────────────────────────────────────────────────

    private JsonNode responseObject(JsonNode body) {
        if (body == null || !body.path("success").asBoolean(false)) {
            throw new riderException(
                    body != null ? body.path("message").asText("NMS request failed") : "NMS request failed",
                    HttpStatus.BAD_GATEWAY);
        }
        return body.path(IntegrationConstants.RESPONSE_OBJECT);
    }

    private String mapSegment(String targetAudience) {
        if (targetAudience == null) return "ALL";
        return switch (targetAudience.toUpperCase()) {
            case "ALL" -> "ALL";
            case "USERS" -> "USERS";
            case "DRIVERS" -> "DRIVERS";
            default -> throw riderException.badRequest("Unsupported target audience: " + targetAudience);
        };
    }

    private String mapChannel(String channel) {
        if (channel == null) return "IN_APP";
        return switch (channel.toUpperCase()) {
            case "PUSH" -> "FCM_PUSH";
            case "SMS" -> "SMS";
            case "IN_APP" -> "IN_APP";
            case "EMAIL" -> "EMAIL";
            case "WHATSAPP" -> "WHATSAPP";
            default -> throw riderException.badRequest("Unsupported channel: " + channel);
        };
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private BroadcastRecord toRecord(JsonNode n) {
        BroadcastRecord r = new BroadcastRecord();
        r.setId(n.path("id").asText(null));
        r.setTitle(n.path("title").asText(null));
        r.setMessage(n.path("message").asText(null));
        r.setTargetAudience(n.path("segment").asText(null));
        r.setTargetCity(n.path("city").asText(null));
        List<String> channels = new ArrayList<>();
        n.path("channels").forEach(c -> channels.add(c.asText()));
        r.setChannels(channels);
        r.setStatus(mapStatus(n.path("status").asText(null)));
        r.setScheduledAt(parseInstant(n.path("scheduledAt").asText(null)));
        r.setCreatedAt(parseInstant(n.path("createdAt").asText(null)));
        return r;
    }

    private String mapStatus(String nmsStatus) {
        if (nmsStatus == null) return null;
        return switch (nmsStatus) {
            case "PENDING", "SENDING" -> "SCHEDULED";
            default -> nmsStatus;
        };
    }

    private Map<String, Object> toTemplateMap(JsonNode n) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", n.path("id").asText(null));
        m.put("name", n.path("name").asText(null));
        m.put("event", n.path("event").asText(null));
        String rawChannel = n.path("channel").asText(null);
        m.put("channel", "FCM_PUSH".equals(rawChannel) ? "PUSH" : rawChannel);
        m.put("subject", n.path("subject").asText(null));
        String encodedBody = n.path("body").asText(null);
        m.put("body", decodeBase64(encodedBody));
        m.put("active", n.path("active").asBoolean(true));
        return m;
    }

    private String decodeBase64(String encoded) {
        if (encoded == null || encoded.isBlank()) return "";
        try {
            return new String(Base64.getDecoder().decode(encoded), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            return encoded;
        }
    }

    private Instant parseInstant(String value) {
        return TolerantTimestamps.toInstant(value, legacyClock.getZone());
    }
}
