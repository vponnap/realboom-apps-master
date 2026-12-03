package com.railcab.config.qa.adapter.out.audit;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import com.railcab.config.qa.domain.QaStudioCase;

/**
 * The short, non-secret description of a studio case that goes into its audit event (the audit service keeps detail
 * values to 500 characters): what the request is, not what it carries. Pure and stateless.
 */
final class QaStudioAuditSummary {

    private static final int MAX = 480;

    private QaStudioAuditSummary() {
    }

    /** For example {@code enabled=true suite=SMOKE auth=QA_ADMIN GET /api/v1/x assertions=3 bodyBytes=0 query=1 headers=0}. */
    static String of(QaStudioCase c) {
        if (c == null) {
            return "";
        }
        String text = "name=" + c.name() + " module=" + c.module() + " enabled=" + c.enabled() + " suite=" + c.suite() + " auth=" + c.auth()
                + " " + c.method() + " " + c.path() + " assertions=" + c.assertions().size() + " bodyBytes="
                + (c.body() == null ? 0 : c.body().getBytes(StandardCharsets.UTF_8).length) + " query=" + c.query().size() + " headers="
                + c.headers().size();
        return text.length() > MAX ? text.substring(0, MAX) : text;
    }

    /** The names of the fields that differ between the two versions, for example {@code name,path,assertions}. */
    static String changed(QaStudioCase before, QaStudioCase after) {
        if (before == null || after == null) {
            return "";
        }
        List<String> names = new ArrayList<>();
        add(names, "name", before.name(), after.name());
        add(names, "description", before.description(), after.description());
        add(names, "module", before.module(), after.module());
        add(names, "subModule", before.subModule(), after.subModule());
        add(names, "suite", before.suite(), after.suite());
        add(names, "enabled", before.enabled(), after.enabled());
        add(names, "auth", before.auth(), after.auth());
        add(names, "method", before.method(), after.method());
        add(names, "path", before.path(), after.path());
        add(names, "query", before.query(), after.query());
        add(names, "headers", before.headers(), after.headers());
        add(names, "body", before.body(), after.body());
        add(names, "assertions", before.assertions(), after.assertions());
        return String.join(",", names);
    }

    private static void add(List<String> names, String field, Object before, Object after) {
        if (!Objects.equals(before, after)) {
            names.add(field);
        }
    }
}
