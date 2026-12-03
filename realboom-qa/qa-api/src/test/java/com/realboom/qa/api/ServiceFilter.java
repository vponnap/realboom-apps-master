package com.realboom.qa.api;

import com.realboom.qa.core.Config;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Which services the endpoint checks should cover. Set {@code QA_MATRIX_SERVICES} (or {@code matrix.services}) to a comma-separated
 * list such as {@code uam,dms,nms}; leave it empty or {@code all} for every service. The endpoint lists are already in priority order
 * (uam, dms, nms, config, audit, ...), so a full run reports the most important services first.
 */
final class ServiceFilter {
    private static final List<String> SELECTED = read();

    private ServiceFilter() {
    }

    static boolean selected(String service) {
        return SELECTED.isEmpty() || SELECTED.contains(service.toLowerCase(Locale.ROOT));
    }

    private static List<String> read() {
        String value = Config.find("matrix.services");
        if (value == null || value.isBlank() || value.trim().equalsIgnoreCase("all")) {
            return List.of();
        }
        return Arrays.stream(value.split(",")).map(s -> s.trim().toLowerCase(Locale.ROOT)).filter(s -> !s.isEmpty()).toList();
    }
}
