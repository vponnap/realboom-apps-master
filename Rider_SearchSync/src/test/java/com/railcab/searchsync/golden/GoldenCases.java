package com.railcab.searchsync.golden;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The golden fixtures: for each owning entity, the logical sample, what the service logic ({@link ReferenceLogic}) makes of
 * it, and the same sample in the storage shape of each backend (nested Mongo document, flat SQL row), so that one run
 * proves the Mongo job and the SQL job produce the same document as the service.
 */
final class GoldenCases {

    /** One logical entity in both storage shapes, with the service's own slot map. */
    record Sample(String label, String key, Instant createdAt, Map<String, Object> serviceSlots, Map<String, Object> mongoRow,
                  Map<String, Object> sqlRow) {
    }

    /** The jobs of an entity and its samples. */
    record Case(String name, String mongoJob, String sqlJob, List<Sample> samples) {
    }

    static final Instant CREATED = Instant.parse("2026-01-02T03:04:05Z");

    private GoldenCases() {
    }

    static List<Case> all() {
        return List.of(user(), role(), tenant(), application(), apiClient(), securityPolicy(), document(), template(), profile());
    }

    private static Map<String, Object> mongo(Object... kv) {
        return map(new LinkedHashMap<>(), kv);
    }

    private static Map<String, Object> sql(Object... kv) {
        return map(new TreeMap<>(String.CASE_INSENSITIVE_ORDER), kv);
    }

    private static Map<String, Object> map(Map<String, Object> target, Object... kv) {
        for (int i = 0; i < kv.length; i += 2) {
            target.put((String) kv[i], kv[i + 1]);
        }
        return target;
    }

    private static Date date(Instant instant) {
        return Date.from(instant);
    }

    private static Instant utc(LocalDateTime time) {
        return time.atZone(ZoneOffset.UTC).toInstant();
    }

    // ------------------------------------------------------------------------------------------------ UAM user

    private static Case user() {
        List<String> roles = List.of("ADMIN", "AUDITOR");
        Sample full = new Sample("full", "u-1", CREATED,
                ReferenceLogic.user("org-1", "asha.k", "asha@example.com", new String[] {"+91", "98765 43210"}, "ACTIVE", "Asha K",
                        new String[] {"Asha", "", "Rao"}, roles),
                mongo("_id", "u-1", "tenantId", "org-1", "userName", "asha.k", "email", "asha@example.com",
                        "phoneNumber", mongo("countryCode", "+91", "number", "98765 43210"), "status", "ACTIVE", "displayName", "Asha K",
                        "fullName", mongo("firstName", "Asha", "middleName", "", "lastName", "Rao"), "roles", roles,
                        "audit", mongo("createdAt", date(CREATED), "updatedAt", date(CREATED))),
                sql("id", "u-1", "tenant_id", "org-1", "user_name", "asha.k", "email", "asha@example.com", "country_code", "+91",
                        "number", "98765 43210", "status", "ACTIVE", "display_name", "Asha K", "first_name", "Asha", "middle_name", "",
                        "last_name", "Rao", "roles", "ADMIN,AUDITOR", "created_at", CREATED, "updated_at", CREATED));
        Sample sparse = new Sample("platform admin without tenant, phone, name or roles", "u-2", CREATED,
                ReferenceLogic.user(null, "root", "root@example.com", null, "ACTIVE", null, null, List.of()),
                mongo("_id", "u-2", "userName", "root", "email", "root@example.com", "status", "ACTIVE", "roles", List.of(),
                        "audit", mongo("createdAt", date(CREATED))),
                sql("id", "u-2", "tenant_id", null, "user_name", "root", "email", "root@example.com", "country_code", null, "number", null,
                        "status", "ACTIVE", "display_name", null, "first_name", null, "middle_name", null, "last_name", null,
                        "roles", null, "created_at", CREATED, "updated_at", CREATED));
        return new Case("USER", "uam-user-mongo", "uam-user-postgres", List.of(full, sparse));
    }

    // ------------------------------------------------------------------------------------------------ UAM role

    private static Case role() {
        LocalDateTime from = LocalDateTime.parse("2026-02-01T00:00:00");
        LocalDateTime until = LocalDateTime.parse("2026-12-31T23:59:59");
        List<String> permissions = List.of("USER_LIST", "USER_READ");
        Sample full = new Sample("organization role", "r-1", CREATED,
                ReferenceLogic.role("org-1", "TEAM_LEAD", "Team lead", "Leads a team", true, "DIRECT", permissions, false, from, until),
                mongo("_id", "r-1", "tenantId", "org-1", "code", "TEAM_LEAD", "name", "Team lead", "description", "Leads a team",
                        "active", true, "assignmentType", "DIRECT", "permissions", permissions, "systemRole", false,
                        "effectiveFrom", date(utc(from)), "effectiveUntil", date(utc(until)), "audit", mongo("createdAt", date(CREATED))),
                sql("id", "r-1", "tenant_id", "org-1", "code", "TEAM_LEAD", "name", "Team lead", "description", "Leads a team",
                        "active", true, "assignment_type", "DIRECT", "system_role", false, "effective_from", utc(from),
                        "effective_until", utc(until), "permissions", "USER_LIST,USER_READ", "created_at", CREATED, "updated_at", CREATED));
        Sample system = new Sample("system role (shared: no tenant)", "r-2", CREATED,
                ReferenceLogic.role(null, "SUPER_ADMIN", "Super admin", null, true, null, List.of(), true, null, null),
                mongo("_id", "r-2", "code", "SUPER_ADMIN", "name", "Super admin", "active", true, "permissions", List.of(),
                        "systemRole", true, "audit", mongo("createdAt", date(CREATED))),
                sql("id", "r-2", "tenant_id", null, "code", "SUPER_ADMIN", "name", "Super admin", "description", null, "active", true,
                        "assignment_type", null, "system_role", true, "effective_from", null, "effective_until", null,
                        "permissions", null, "created_at", CREATED, "updated_at", CREATED));
        return new Case("ROLE", "uam-role-mongo", "uam-role-postgres", List.of(full, system));
    }

    // ------------------------------------------------------------------------------------------------ UAM tenant, application, client, policy

    private static Case tenant() {
        Sample full = new Sample("full", "t-1", CREATED,
                ReferenceLogic.tenant("ACME", "Acme", "Acme Pvt Ltd", "ACTIVE", "ENTERPRISE", "acme.com", "IN", "help@acme.com"),
                mongo("_id", "t-1", "code", "ACME", "name", "Acme", "legalName", "Acme Pvt Ltd", "status", "ACTIVE", "type", "ENTERPRISE",
                        "emailDomain", "acme.com", "country", "IN", "supportEmail", "help@acme.com", "audit", mongo("createdAt", date(CREATED))),
                sql("id", "t-1", "code", "ACME", "name", "Acme", "legal_name", "Acme Pvt Ltd", "status", "ACTIVE", "type", "ENTERPRISE",
                        "email_domain", "acme.com", "country", "IN", "support_email", "help@acme.com", "created_at", CREATED));
        Sample sparse = new Sample("minimal", "t-2", CREATED,
                ReferenceLogic.tenant("DEFAULT", "Default", null, "ACTIVE", null, null, null, null),
                mongo("_id", "t-2", "code", "DEFAULT", "name", "Default", "status", "ACTIVE", "audit", mongo("createdAt", date(CREATED))),
                sql("id", "t-2", "code", "DEFAULT", "name", "Default", "legal_name", null, "status", "ACTIVE", "type", null,
                        "email_domain", null, "country", null, "support_email", null, "created_at", CREATED));
        return new Case("TENANT", "uam-tenant-mongo", "uam-tenant-postgres", List.of(full, sparse));
    }

    private static Case application() {
        Sample full = new Sample("full", "a-1", CREATED,
                ReferenceLogic.application("RIDER_WEB", "Rider web", "WEB", "OAUTH2", "https://rider.example.com", "The web app", true, "platform"),
                mongo("_id", "a-1", "code", "RIDER_WEB", "name", "Rider web", "type", "WEB", "authenticationMode", "OAUTH2",
                        "baseUrl", "https://rider.example.com", "description", "The web app", "active", true, "ownerTeam", "platform",
                        "audit", mongo("createdAt", date(CREATED))),
                sql("id", "a-1", "code", "RIDER_WEB", "name", "Rider web", "type", "WEB", "authentication_mode", "OAUTH2",
                        "base_url", "https://rider.example.com", "description", "The web app", "active", true, "owner_team", "platform",
                        "created_at", CREATED));
        Sample sparse = new Sample("inactive, nothing optional", "a-2", CREATED,
                ReferenceLogic.application("OLD", "Old", null, null, null, null, false, null),
                mongo("_id", "a-2", "code", "OLD", "name", "Old", "active", false, "audit", mongo("createdAt", date(CREATED))),
                sql("id", "a-2", "code", "OLD", "name", "Old", "type", null, "authentication_mode", null, "base_url", null,
                        "description", null, "active", false, "owner_team", null, "created_at", CREATED));
        return new Case("APPLICATION", "uam-application-mongo", "uam-application-postgres", List.of(full, sparse));
    }

    private static Case apiClient() {
        Sample full = new Sample("full", "c-1", CREATED,
                ReferenceLogic.apiClient("org-1", "client-123", "Payments", "CONFIDENTIAL", "CLIENT_SECRET_BASIC", true, "app-9", "Pays"),
                mongo("_id", "c-1", "tenantId", "org-1", "clientId", "client-123", "name", "Payments", "clientType", "CONFIDENTIAL",
                        "authenticationMethod", "CLIENT_SECRET_BASIC", "active", true, "applicationId", "app-9", "description", "Pays",
                        "audit", mongo("createdAt", date(CREATED))),
                sql("id", "c-1", "tenant_id", "org-1", "client_id", "client-123", "name", "Payments", "client_type", "CONFIDENTIAL",
                        "authentication_method", "CLIENT_SECRET_BASIC", "active", true, "application_id", "app-9", "description", "Pays",
                        "created_at", CREATED));
        Sample sparse = new Sample("no tenant, no description", "c-2", CREATED,
                ReferenceLogic.apiClient(null, "client-9", "Batch", null, null, null, null, null),
                mongo("_id", "c-2", "clientId", "client-9", "name", "Batch", "audit", mongo("createdAt", date(CREATED))),
                sql("id", "c-2", "tenant_id", null, "client_id", "client-9", "name", "Batch", "client_type", null,
                        "authentication_method", null, "active", null, "application_id", null, "description", null, "created_at", CREATED));
        return new Case("API_CLIENT", "uam-api-client-mongo", "uam-api-client-postgres", List.of(full, sparse));
    }

    private static Case securityPolicy() {
        Sample full = new Sample("full", "p-1", CREATED,
                ReferenceLogic.securityPolicy("org-1", "Strict", "app-9", true, "Strict policy", false),
                mongo("_id", "p-1", "tenantId", "org-1", "name", "Strict", "applicationId", "app-9", "active", true,
                        "description", "Strict policy", "systemPolicy", false, "audit", mongo("createdAt", date(CREATED))),
                sql("id", "p-1", "tenant_id", "org-1", "name", "Strict", "application_id", "app-9", "active", true,
                        "description", "Strict policy", "system_policy", false, "created_at", CREATED));
        Sample sparse = new Sample("system policy without tenant", "p-2", CREATED,
                ReferenceLogic.securityPolicy(null, "Default", null, true, null, true),
                mongo("_id", "p-2", "name", "Default", "active", true, "systemPolicy", true, "audit", mongo("createdAt", date(CREATED))),
                sql("id", "p-2", "tenant_id", null, "name", "Default", "application_id", null, "active", true, "description", null,
                        "system_policy", true, "created_at", CREATED));
        return new Case("SECURITY_POLICY", "uam-security-policy-mongo", "uam-security-policy-postgres", List.of(full, sparse));
    }

    // ------------------------------------------------------------------------------------------------ DMS document

    private static Case document() {
        Instant retention = Instant.parse("2031-01-02T03:04:05Z");
        Sample full = new Sample("full", "d-1", CREATED,
                ReferenceLogic.document("org-1", "report.pdf", "KYC", "u-1", "ACTIVE", "application/pdf", "S3", "CLEAN", 2048, CREATED, retention),
                mongo("_id", "d-1", "tenantId", "org-1", "originalFileName", "report.pdf", "category", "KYC", "ownerId", "u-1",
                        "status", "ACTIVE", "contentType", "application/pdf", "provider", "S3", "scanStatus", "CLEAN", "sizeBytes", 2048L,
                        "createdAt", date(CREATED), "retentionUntil", date(retention)),
                sql("id", "d-1", "tenant_id", "org-1", "original_file_name", "report.pdf", "category", "KYC", "owner_id", "u-1",
                        "status", "ACTIVE", "content_type", "application/pdf", "provider", "S3", "scan_status", "CLEAN", "size_bytes", 2048L,
                        "created_at", CREATED, "retention_until", retention));
        Sample sparse = new Sample("document stored before organizations", "d-2", CREATED,
                ReferenceLogic.document(null, "old.txt", null, "u-1", "ACTIVE", "text/plain", "LOCAL", null, 0, CREATED, null),
                mongo("_id", "d-2", "originalFileName", "old.txt", "ownerId", "u-1", "status", "ACTIVE", "contentType", "text/plain",
                        "provider", "LOCAL", "sizeBytes", 0L, "createdAt", date(CREATED)),
                sql("id", "d-2", "tenant_id", null, "original_file_name", "old.txt", "category", null, "owner_id", "u-1", "status", "ACTIVE",
                        "content_type", "text/plain", "provider", "LOCAL", "scan_status", null, "size_bytes", 0L, "created_at", CREATED,
                        "retention_until", null));
        return new Case("DOCUMENT", "dms-document-mongo", "dms-document-postgres", List.of(full, sparse));
    }

    // ------------------------------------------------------------------------------------------------ NMS template

    private static Case template() {
        LocalDateTime created = LocalDateTime.parse("2026-03-04T05:06:07");
        LocalDateTime updated = LocalDateTime.parse("2026-03-05T06:07:08");
        Sample full = new Sample("organization template", "n-1", utc(created),
                ReferenceLogic.template("org-1", "Ride booked - Email", "RIDE_BOOKED", "EMAIL", true, "DLT-1", created, updated),
                mongo("_id", "n-1", "tenantId", "org-1", "name", "Ride booked - Email", "event", "RIDE_BOOKED", "channel", "EMAIL",
                        "active", true, "externalTemplateId", "DLT-1", "createdAt", date(utc(created)), "updatedAt", date(utc(updated))),
                sql("id", "n-1", "tenant_id", "org-1", "name", "Ride booked - Email", "event", "RIDE_BOOKED", "channel", "EMAIL",
                        "active", true, "external_template_id", "DLT-1", "created_at", utc(created), "updated_at", utc(updated)));
        Sample shared = new Sample("shared inactive template (MySQL tinyint)", "n-2", utc(created),
                ReferenceLogic.template(null, "Default SMS", "RIDE_BOOKED", "SMS", false, null, created, null),
                mongo("_id", "n-2", "name", "Default SMS", "event", "RIDE_BOOKED", "channel", "SMS", "active", false,
                        "createdAt", date(utc(created))),
                sql("id", "n-2", "tenant_id", null, "name", "Default SMS", "event", "RIDE_BOOKED", "channel", "SMS", "active", 0,
                        "external_template_id", null, "created_at", utc(created), "updated_at", null));
        return new Case("NOTIFICATION_TEMPLATE", "nms-template-mongo", "nms-template-sql", List.of(full, shared));
    }

    // ------------------------------------------------------------------------------------------------ matrimony profile

    private static Case profile() {
        LocalDate dob = LocalDate.parse("1994-05-17");
        List<String> photos = List.of("photo-1", "photo-2");
        Sample full = new Sample("full", "m-1", CREATED,
                ReferenceLogic.profile("user-7", "Asha Rao", "FEMALE", "APPROVED", "Hyderabad", "Telangana", "India", "Reddy", "Hindu",
                        "B.Tech", "Engineer", "VEGETARIAN", "NUCLEAR", "NEVER_MARRIED", photos, dob, 162, 1_800_000L),
                mongo("_id", "m-1", "userId", "user-7", "fullName", "Asha Rao", "gender", "FEMALE", "reviewStatus", "APPROVED",
                        "city", "Hyderabad", "state", "Telangana", "country", "India", "community", "Reddy", "religion", "Hindu",
                        "education", "B.Tech", "profession", "Engineer", "diet", "VEGETARIAN", "familyType", "NUCLEAR",
                        "maritalStatus", "NEVER_MARRIED", "photoIds", photos, "dateOfBirth", date(dob.atStartOfDay(ZoneOffset.UTC).toInstant()),
                        "heightCm", 162, "annualIncome", 1_800_000L, "createdAt", date(CREATED), "updatedAt", date(CREATED)),
                sql("id", "m-1", "user_id", "user-7", "full_name", "Asha Rao", "gender", 1, "review_status", "APPROVED", "city", "Hyderabad",
                        "state", "Telangana", "country", "India", "community", "Reddy", "religion", "Hindu", "education", "B.Tech",
                        "profession", "Engineer", "diet", "VEGETARIAN", "family_type", "NUCLEAR", "marital_status", 0,
                        "primary_photo_id", "photo-1", "date_of_birth", dob, "height_cm", 162, "annual_income", 1_800_000L,
                        "created_at", CREATED, "updated_at", CREATED));
        Sample sparse = new Sample("new profile: no photo, income or height", "m-2", CREATED,
                ReferenceLogic.profile("user-8", "Ravi Kumar", "MALE", "PENDING_REVIEW", null, null, null, null, null, null, null, null,
                        null, "DIVORCED", List.of(), dob, null, null),
                mongo("_id", "m-2", "userId", "user-8", "fullName", "Ravi Kumar", "gender", "MALE", "reviewStatus", "PENDING_REVIEW",
                        "maritalStatus", "DIVORCED", "photoIds", new ArrayList<String>(),
                        "dateOfBirth", date(dob.atStartOfDay(ZoneOffset.UTC).toInstant()), "createdAt", date(CREATED)),
                sql("id", "m-2", "user_id", "user-8", "full_name", "Ravi Kumar", "gender", 0, "review_status", "PENDING_REVIEW", "city", null,
                        "state", null, "country", null, "community", null, "religion", null, "education", null, "profession", null,
                        "diet", null, "family_type", null, "marital_status", 1, "primary_photo_id", null, "date_of_birth", dob,
                        "height_cm", null, "annual_income", null, "created_at", CREATED, "updated_at", CREATED));
        return new Case("MATRIMONY_PROFILE", "matrimony-profile-mongo", "matrimony-profile-sql", List.of(full, sparse));
    }
}
