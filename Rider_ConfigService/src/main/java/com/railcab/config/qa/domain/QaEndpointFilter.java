package com.railcab.config.qa.domain;

/**
 * Which endpoints a query is about; null means "any".
 *
 * @param module     catalog module
 * @param subModule  catalog sub-module
 * @param method     HTTP method
 * @param tested     true = called at least once, false = never called
 * @param documented true = in the current catalog, false = not
 * @param q          text found in the path, module, sub-module or privilege name (case-insensitive)
 */
public record QaEndpointFilter(String module, String subModule, String method, Boolean tested, Boolean documented, String q) {

    public static QaEndpointFilter all() {
        return new QaEndpointFilter(null, null, null, null, null, null);
    }
}
