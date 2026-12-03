package com.railcab.config.coverage.domain;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Validates a collector document (schemaVersion 1) given as a parsed JSON tree. Pure and stateless: it collects up
 * to {@link CoverageConstants#MAX_ERRORS} problems and throws {@link CoverageValidationException} when any exist.
 */
public final class CoverageDocumentValidator {

    private CoverageDocumentValidator() {
    }

    /**
     * Checks the document.
     *
     * @param document the parsed JSON object, may be null
     * @throws CoverageValidationException when the document breaks any rule
     */
    public static void validate(Map<String, Object> document) {
        Problems problems = new Problems();
        if (document == null) {
            problems.add("document: must be a JSON object");
        } else {
            checkDocument(document, problems);
        }
        if (!problems.list.isEmpty()) {
            throw new CoverageValidationException(problems.list);
        }
    }

    private static void checkDocument(Map<String, Object> doc, Problems problems) {
        Object version = doc.get("schemaVersion");
        if (!(version instanceof Number n) || n.doubleValue() != CoverageConstants.SCHEMA_VERSION) {
            problems.add("schemaVersion: must be " + CoverageConstants.SCHEMA_VERSION);
        }
        instantField(doc.get("generatedAt"), "generatedAt", true, problems);
        checkSource(doc.get(CoverageConstants.FIELD_SOURCE), problems);
        checkThresholds(doc.get(CoverageConstants.FIELD_THRESHOLDS), problems);
        Object projects = doc.get(CoverageConstants.FIELD_PROJECTS);
        if (!(projects instanceof List<?> list)) {
            problems.add("projects: must be an array");
            return;
        }
        if (list.size() < CoverageConstants.MIN_PROJECTS || list.size() > CoverageConstants.MAX_PROJECTS) {
            problems.add("projects: must contain " + CoverageConstants.MIN_PROJECTS + " to "
                    + CoverageConstants.MAX_PROJECTS + " entries");
            return;
        }
        Set<String> keys = new HashSet<>();
        for (int i = 0; i < list.size() && !problems.full(); i++) {
            checkProject(list.get(i), "projects[" + i + "]", keys, problems);
        }
    }

    private static void checkSource(Object source, Problems problems) {
        if (source == null) {
            return;
        }
        if (!(source instanceof Map<?, ?> map)) {
            problems.add("source: must be an object");
            return;
        }
        for (String field : List.of(CoverageConstants.FIELD_GIT_BRANCH, CoverageConstants.FIELD_GIT_COMMIT)) {
            Object v = map.get(field);
            if (v != null && (!(v instanceof String s) || s.length() > CoverageConstants.MAX_GIT_VALUE_LENGTH)) {
                problems.add("source." + field + ": must be a string of at most "
                        + CoverageConstants.MAX_GIT_VALUE_LENGTH + " characters or null");
            }
        }
    }

    private static void checkThresholds(Object thresholds, Problems problems) {
        if (!(thresholds instanceof Map<?, ?> map)) {
            problems.add("thresholds: must be an object with floor and target");
            return;
        }
        Double floor = percent(map.get(CoverageConstants.FIELD_FLOOR));
        Double target = percent(map.get(CoverageConstants.FIELD_TARGET));
        if (floor == null) {
            problems.add("thresholds.floor: must be a number from 0 to 100");
        }
        if (target == null) {
            problems.add("thresholds.target: must be a number from 0 to 100");
        }
        if (floor != null && target != null && floor > target) {
            problems.add("thresholds: floor must not exceed target");
        }
    }

    private static void checkProject(Object raw, String path, Set<String> keys, Problems problems) {
        if (!(raw instanceof Map<?, ?> project)) {
            problems.add(path + ": must be an object");
            return;
        }
        Object key = project.get("key");
        if (!(key instanceof String k) || !CoverageConstants.PROJECT_KEY.matcher(k).matches()) {
            problems.add(path + ".key: must be 1 to " + CoverageConstants.MAX_KEY_LENGTH
                    + " characters from A-Z a-z 0-9 _ . -");
        } else if (!keys.add(k)) {
            problems.add(path + ".key: duplicate project key");
        }
        Object kind = project.get("kind");
        if (!(kind instanceof String ks) || !CoverageConstants.KINDS.contains(ks)) {
            problems.add(path + ".kind: must be backend or web");
        }
        Object status = project.get(CoverageConstants.FIELD_STATUS);
        boolean statusValid = status instanceof String ss && CoverageConstants.STATUSES.contains(ss);
        if (!statusValid) {
            problems.add(path + ".status: must be ok or missing");
        }
        instantField(project.get("measuredAt"), path + ".measuredAt", false, problems);
        boolean ok = statusValid && CoverageConstants.STATUS_OK.equals(status);
        checkMetrics(project.get(CoverageConstants.FIELD_METRICS), path + ".metrics", ok, statusValid, problems);
        checkGroups(project.get("groups"), path + ".groups", problems);
    }

    private static void checkMetrics(Object metrics, String path, boolean ok, boolean statusValid, Problems problems) {
        if (metrics == null) {
            if (ok) {
                problems.add(path + ": required when status is ok");
            }
            return;
        }
        if (statusValid && !ok) {
            problems.add(path + ": must be null when status is missing");
            return;
        }
        if (!(metrics instanceof Map<?, ?> map)) {
            problems.add(path + ": must be an object or null");
            return;
        }
        for (String name : CoverageConstants.REQUIRED_METRICS) {
            figure(map.get(name), path + "." + name, false, problems);
        }
        for (String name : CoverageConstants.OPTIONAL_METRICS) {
            figure(map.get(name), path + "." + name, true, problems);
        }
    }

    private static void checkGroups(Object groups, String path, Problems problems) {
        if (groups == null) {
            return;
        }
        if (!(groups instanceof List<?> list)) {
            problems.add(path + ": must be an array");
            return;
        }
        if (list.size() > CoverageConstants.MAX_GROUPS_PER_PROJECT) {
            problems.add(path + ": at most " + CoverageConstants.MAX_GROUPS_PER_PROJECT + " groups");
            return;
        }
        for (int i = 0; i < list.size() && !problems.full(); i++) {
            String gp = path + "[" + i + "]";
            if (!(list.get(i) instanceof Map<?, ?> group)) {
                problems.add(gp + ": must be an object");
                continue;
            }
            Object name = group.get("name");
            if (!(name instanceof String s) || s.isBlank() || s.length() > CoverageConstants.MAX_GROUP_NAME_LENGTH) {
                problems.add(gp + ".name: must be 1 to " + CoverageConstants.MAX_GROUP_NAME_LENGTH + " characters");
            }
            figure(group.get("lines"), gp + ".lines", false, problems);
        }
    }

    /** A figure is {covered,total,pct} with 0 <= covered <= total and 0 <= pct <= 100. */
    private static void figure(Object value, String path, boolean nullable, Problems problems) {
        if (value == null) {
            if (!nullable) {
                problems.add(path + ": required");
            }
            return;
        }
        if (!(value instanceof Map<?, ?> map)) {
            problems.add(path + ": must be an object {covered,total,pct}");
            return;
        }
        Long covered = count(map.get("covered"));
        Long total = count(map.get("total"));
        if (covered == null || total == null) {
            problems.add(path + ": covered and total must be non-negative whole numbers");
        } else if (covered > total) {
            problems.add(path + ": covered must not exceed total");
        }
        if (percent(map.get(CoverageConstants.FIELD_PCT)) == null) {
            problems.add(path + ".pct: must be a number from 0 to 100");
        }
    }

    private static void instantField(Object value, String path, boolean required, Problems problems) {
        if (value == null) {
            if (required) {
                problems.add(path + ": required ISO-8601 timestamp");
            }
            return;
        }
        try {
            if (!(value instanceof String s)) {
                throw new DateTimeParseException("not text", String.valueOf(value), 0);
            }
            Instant.parse(s);
        } catch (DateTimeParseException ex) {
            problems.add(path + ": must be an ISO-8601 UTC timestamp");
        }
    }

    /** A number from 0 to 100, or null when the value is not one. */
    static Double percent(Object value) {
        if (value instanceof Number n) {
            double d = n.doubleValue();
            if (!Double.isNaN(d) && d >= 0 && d <= 100) {
                return d;
            }
        }
        return null;
    }

    private static Long count(Object value) {
        if (value instanceof Number n && n.doubleValue() >= 0 && n.doubleValue() == Math.rint(n.doubleValue())
                && n.doubleValue() < Long.MAX_VALUE) {
            return n.longValue();
        }
        return null;
    }

    /** Bounded list of problems. */
    private static final class Problems {
        private final List<String> list = new ArrayList<>();

        void add(String problem) {
            if (list.size() < CoverageConstants.MAX_ERRORS) {
                list.add(problem);
            }
        }

        boolean full() {
            return list.size() >= CoverageConstants.MAX_ERRORS;
        }
    }
}
