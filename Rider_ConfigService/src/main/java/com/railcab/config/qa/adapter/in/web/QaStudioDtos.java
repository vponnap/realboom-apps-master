package com.railcab.config.qa.adapter.in.web;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.railcab.config.qa.application.QaStudioDraft;
import com.railcab.config.qa.domain.QaStudioAssertion;
import com.railcab.config.qa.domain.QaStudioCase;

/** Request and response shapes of the Test Case Studio API (field names as in docs/QA_DASHBOARD_DESIGN.md section 8). */
public final class QaStudioDtos {

    private QaStudioDtos() {
    }

    /** One check on the response. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record AssertionDto(String type, String path, String name, Object expected) {
        QaStudioAssertion toAssertion() {
            return new QaStudioAssertion(type, path, name, expected);
        }

        static AssertionDto of(QaStudioAssertion a) {
            return new AssertionDto(a.type(), a.path(), a.name(), a.expected());
        }
    }

    /** Create or replace of a case; {@code version} is required on a replace. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record StudioCaseRequest(String name, String description, String module, String subModule, String suite, Boolean enabled,
                                    String auth, String method, String path, Map<String, String> query, Map<String, String> headers,
                                    String body, List<AssertionDto> assertions, Long version) {
        QaStudioDraft toDraft() {
            return new QaStudioDraft(name, description, module, subModule, suite, enabled, auth, method, path, query, headers, body,
                    assertions == null ? null : assertions.stream().map(a -> a == null ? null : a.toAssertion()).toList(), version);
        }
    }

    /** Switch a case on or off. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record EnabledRequest(Boolean enabled) {
    }

    /** A whole case. */
    public record StudioCaseResponse(String id, String tcId, String name, String description, String module, String subModule,
                                     String suite, boolean enabled, String auth, String method, String path,
                                     Map<String, String> query, Map<String, String> headers, String body,
                                     List<AssertionDto> assertions, Long version, String createdBy, Instant createdAt,
                                     String updatedBy, Instant updatedAt) {
        static StudioCaseResponse of(QaStudioCase c) {
            return new StudioCaseResponse(c.id(), c.tcId(), c.name(), c.description(), c.module(), c.subModule(), c.suite(), c.enabled(),
                    c.auth(), c.method(), c.path(), c.query(), c.headers(), c.body(),
                    c.assertions().stream().map(AssertionDto::of).toList(), c.version(), c.createdBy(), c.createdAt(), c.updatedBy(),
                    c.updatedAt());
        }
    }

    /** A case in the list: no body and no assertions, but how many assertions there are. */
    public record StudioCaseItem(String id, String tcId, String name, String description, String module, String subModule, String suite,
                                 boolean enabled, String auth, String method, String path, Map<String, String> query,
                                 Map<String, String> headers, int assertionCount, Long version, String createdBy, Instant createdAt,
                                 String updatedBy, Instant updatedAt) {
        static StudioCaseItem of(QaStudioCase c) {
            return new StudioCaseItem(c.id(), c.tcId(), c.name(), c.description(), c.module(), c.subModule(), c.suite(), c.enabled(),
                    c.auth(), c.method(), c.path(), c.query(), c.headers(), c.assertions().size(), c.version(), c.createdBy(),
                    c.createdAt(), c.updatedBy(), c.updatedAt());
        }
    }

    /** One page of the list. */
    public record StudioPageResponse(List<StudioCaseItem> items, int page, int size, long totalElements, int totalPages) {
    }
}
