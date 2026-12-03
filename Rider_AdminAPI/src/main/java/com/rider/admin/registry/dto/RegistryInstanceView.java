package com.rider.admin.registry.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

/** One running instance of a service, as registered in Eureka. Timestamps are ISO-8601 (UTC). */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record RegistryInstanceView(
        String instanceId,
        String host,
        String ip,
        Integer port,
        /** UP, DOWN, STARTING, OUT_OF_SERVICE or UNKNOWN. */
        String status,
        String healthCheckUrl,
        String homePageUrl,
        String zone,
        String registeredAt,
        String upSince,
        String lastRenewedAt
) {
}
