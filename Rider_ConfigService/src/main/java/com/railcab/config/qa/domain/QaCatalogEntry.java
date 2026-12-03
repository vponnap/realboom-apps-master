package com.railcab.config.qa.domain;

import java.util.List;

/**
 * One entry of the gateway privilege catalog as sent by the publish script.
 *
 * @param privilegeId   catalog id
 * @param privilegeName catalog name such as CONFIG_QA_RUN_LIST
 * @param method        HTTP methods; when empty they are derived from the operation
 * @param path          path pattern, for example {@code /api/v1/config/qa/runs/{runId}}
 * @param service       owning service slug
 * @param module        catalog module
 * @param subModule     catalog sub-module
 * @param operation     CREATE, READ, LIST, UPDATE, DELETE or MANAGE
 * @param description   catalog description
 */
public record QaCatalogEntry(Integer privilegeId, String privilegeName, List<String> method, String path, String service,
                             String module, String subModule, String operation, String description) {

    /** The upper-case methods this entry covers: the listed ones, else the ones of its operation. */
    public List<String> methods() {
        if (method != null && !method.isEmpty()) {
            return method.stream().map(m -> m.toUpperCase(java.util.Locale.ROOT)).distinct().toList();
        }
        return QaEndpointMethods.forOperation(operation);
    }
}
