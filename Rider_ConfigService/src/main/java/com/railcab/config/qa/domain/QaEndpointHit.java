package com.railcab.config.qa.domain;

import java.util.List;

/**
 * Calls one scenario made to one endpoint, as reported by the publish script.
 *
 * @param method   HTTP method
 * @param path     path without query, ids already replaced by {@code {id}}
 * @param count    how many calls, at least 1
 * @param statuses the distinct response statuses seen
 */
public record QaEndpointHit(String method, String path, Integer count, List<Integer> statuses) {
}
