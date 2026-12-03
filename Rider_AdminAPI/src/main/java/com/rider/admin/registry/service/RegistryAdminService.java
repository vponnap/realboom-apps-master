package com.rider.admin.registry.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.rider.admin.integration.registry.EurekaRegistryClient;
import com.rider.admin.registry.dto.RegistryAppView;
import com.rider.admin.registry.dto.RegistryInstanceView;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Admin view of the service registry: which services are registered and how healthy they are. */
@Service
@RequiredArgsConstructor
public class RegistryAdminService {

    private final EurekaRegistryClient registry;

    /** Every registered service with its instances, services sorted by name. */
    public List<RegistryAppView> applications() {
        return toApps(registry.applications());
    }

    /**
     * Maps Eureka's {@code /eureka/apps} JSON. Eureka's JSON codec writes a single application or a
     * single instance as an object rather than a one-element array, so both shapes are accepted.
     */
    static List<RegistryAppView> toApps(JsonNode body) {
        List<RegistryAppView> apps = new ArrayList<>();
        if (body == null) return apps;
        for (JsonNode app : elements(body.path("applications").path("application"))) {
            List<RegistryInstanceView> instances = new ArrayList<>();
            for (JsonNode instance : elements(app.path("instance"))) {
                instances.add(toInstance(instance));
            }
            instances.sort(Comparator.comparing(i -> i.instanceId() == null ? "" : i.instanceId()));
            apps.add(new RegistryAppView(text(app, "name"), instances));
        }
        apps.sort(Comparator.comparing(a -> a.name() == null ? "" : a.name()));
        return apps;
    }

    private static RegistryInstanceView toInstance(JsonNode n) {
        JsonNode lease = n.path("leaseInfo");
        String status = text(n, "status");
        return new RegistryInstanceView(
                text(n, "instanceId"),
                text(n, "hostName"),
                text(n, "ipAddr"),
                n.path("port").path("$").isNumber() ? n.path("port").path("$").asInt() : null,
                status == null ? "UNKNOWN" : status,
                text(n, "healthCheckUrl"),
                text(n, "homePageUrl"),
                text(n.path("metadata"), "zone"),
                instant(lease.path("registrationTimestamp")),
                instant(lease.path("serviceUpTimestamp")),
                instant(lease.path("lastRenewalTimestamp")));
    }

    private static Iterable<JsonNode> elements(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) return List.of();
        if (node.isArray()) return node;
        return List.of(node);
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isMissingNode() || value.isNull() ? null : value.asText();
    }

    /** Eureka timestamps are epoch milliseconds; 0 means "never". */
    private static String instant(JsonNode millis) {
        return millis.isNumber() && millis.asLong() > 0 ? Instant.ofEpochMilli(millis.asLong()).toString() : null;
    }
}
