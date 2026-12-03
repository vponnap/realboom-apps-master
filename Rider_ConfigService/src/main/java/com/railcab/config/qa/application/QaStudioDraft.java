package com.railcab.config.qa.application;

import java.util.List;
import java.util.Map;

import com.railcab.config.qa.domain.QaStudioAssertion;

/**
 * A studio case as typed in, before it is checked.
 *
 * @param name        3 to 150 characters
 * @param description at most 500 characters
 * @param module      area tag
 * @param subModule   at most 100 characters
 * @param suite       REGRESSION or SMOKE
 * @param enabled     on or off; null on an update keeps the stored value, on a create means off
 * @param auth        NONE, QA_ADMIN, CUSTOMER_A or CUSTOMER_B
 * @param method      GET, POST, PUT, PATCH or DELETE
 * @param path        starts with {@code /api/}
 * @param query       query parameters
 * @param headers     extra request headers
 * @param body        JSON text, or null
 * @param assertions  1 to 20 checks, one of them STATUS
 * @param version     the version being edited (required on an update, ignored on a create)
 */
public record QaStudioDraft(String name, String description, String module, String subModule, String suite, Boolean enabled, String auth,
                            String method, String path, Map<String, String> query, Map<String, String> headers, String body,
                            List<QaStudioAssertion> assertions, Long version) {
}
