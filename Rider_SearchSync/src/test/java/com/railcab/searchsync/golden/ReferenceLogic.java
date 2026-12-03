package com.railcab.searchsync.golden;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Hand-copied logic of the owning services' {@code getSearchIndexFields()} methods, written independently of this module's
 * engine (copied from the service sources, not derived from the job definitions). The golden test compares what the shipped
 * job definitions produce with what these methods produce for the same logical entity.
 *
 * <p>Sources, as of the commit this module was written against:
 * Rider_UAM {@code UamUser, UamRole, Tenant, Application, ApiClient, SecurityPolicy, RPhoneNumber, RName};
 * Rider_DMS {@code DocumentMetadata}; Rider_NMS {@code NotificationTemplate};
 * matrimonial-api {@code ProfileSearchSlots}. The services run in UTC in the container images, hence UTC here.
 */
final class ReferenceLogic {

    private ReferenceLogic() {
    }

    /** RPhoneNumber.getConcatString */
    static String phoneConcat(String countryCode, String number) {
        String s = "";
        if (countryCode != null) {
            s = s.concat(countryCode);
        }
        if (number != null) {
            s = s.concat(number);
        }
        return s.replaceAll("[^0-9]", "");
    }

    /** RName.getFullName */
    static String fullName(String firstName, String middleName, String lastName) {
        String fN = "";
        String lN = "";
        String mN = "";
        if (firstName != null) {
            fN = firstName;
            if (fN != null && !fN.isBlank()) {
                fN = fN.concat(" ");
            }
        }
        if (lastName != null) {
            lN = lastName;
        }
        if (middleName != null) {
            mN = middleName;
            if (mN != null && !mN.isBlank()) {
                mN = mN.concat(" ");
            }
        }
        return fN.concat(mN).concat(lN);
    }

    /** UamUser.getSearchIndexFields */
    static Map<String, Object> user(String tenantId, String userName, String email, String[] phone, String status, String displayName,
                                    String[] name, List<String> roles) {
        Map<String, Object> fields = new HashMap<>();
        fields.put("ownerKey", tenantId);
        fields.put("text1", userName);
        fields.put("text2", email);
        fields.put("text3", phone != null ? phoneConcat(phone[0], phone[1]) : null);
        fields.put("text4", status);
        fields.put("text5", tenantId);
        fields.put("text6", displayName);
        fields.put("text7", name != null ? fullName(name[0], name[1], name[2]) : null);
        fields.put("text8", roles != null && !roles.isEmpty() ? String.join(",", roles) : null);
        fields.values().removeIf(Objects::isNull);
        return fields;
    }

    /** UamRole.getSearchIndexFields */
    static Map<String, Object> role(String tenantId, String code, String name, String description, Boolean active, String assignmentType,
                                    List<String> permissions, Boolean systemRole, LocalDateTime effectiveFrom, LocalDateTime effectiveUntil) {
        Map<String, Object> fields = new HashMap<>();
        fields.put("ownerKey", tenantId);
        fields.put("text1", code);
        fields.put("text2", name);
        fields.put("text3", description);
        fields.put("text4", tenantId);
        fields.put("text5", active != null ? active.toString() : null);
        fields.put("text6", assignmentType);
        fields.put("text7", permissions != null && !permissions.isEmpty() ? String.join(",", permissions) : null);
        fields.put("text8", systemRole != null ? systemRole.toString() : null);
        if (effectiveFrom != null) {
            fields.put("date1", effectiveFrom.atZone(ZoneOffset.UTC).toInstant().toString());
        }
        if (effectiveUntil != null) {
            fields.put("date2", effectiveUntil.atZone(ZoneOffset.UTC).toInstant().toString());
        }
        fields.values().removeIf(Objects::isNull);
        return fields;
    }

    /** Tenant.getSearchIndexFields */
    static Map<String, Object> tenant(String code, String name, String legalName, String status, String type, String emailDomain,
                                      String country, String supportEmail) {
        Map<String, Object> fields = new HashMap<>();
        fields.put("text1", code);
        fields.put("text2", name);
        fields.put("text3", legalName);
        fields.put("text4", status);
        fields.put("text5", type);
        fields.put("text6", emailDomain);
        fields.put("text7", country);
        fields.put("text8", supportEmail);
        fields.values().removeIf(Objects::isNull);
        return fields;
    }

    /** Application.getSearchIndexFields */
    static Map<String, Object> application(String code, String name, String type, String authenticationMode, String baseUrl,
                                           String description, Boolean active, String ownerTeam) {
        Map<String, Object> fields = new HashMap<>();
        fields.put("text1", code);
        fields.put("text2", name);
        fields.put("text3", type);
        fields.put("text4", authenticationMode);
        fields.put("text5", baseUrl);
        fields.put("text6", description);
        fields.put("text7", active != null ? active.toString() : null);
        fields.put("text8", ownerTeam);
        fields.values().removeIf(Objects::isNull);
        return fields;
    }

    /** ApiClient.getSearchIndexFields */
    static Map<String, Object> apiClient(String tenantId, String clientId, String name, String clientType, String authenticationMethod,
                                         Boolean active, String applicationId, String description) {
        Map<String, Object> fields = new HashMap<>();
        fields.put("ownerKey", tenantId);
        fields.put("text1", clientId);
        fields.put("text2", name);
        fields.put("text3", clientType);
        fields.put("text4", authenticationMethod);
        fields.put("text5", active != null ? active.toString() : null);
        fields.put("text6", tenantId);
        fields.put("text7", applicationId);
        fields.put("text8", description);
        fields.values().removeIf(Objects::isNull);
        return fields;
    }

    /** SecurityPolicy.getSearchIndexFields */
    static Map<String, Object> securityPolicy(String tenantId, String name, String applicationId, Boolean active, String description,
                                              Boolean systemPolicy) {
        Map<String, Object> fields = new HashMap<>();
        fields.put("ownerKey", tenantId);
        fields.put("text1", name);
        fields.put("text2", tenantId);
        fields.put("text3", applicationId);
        fields.put("text4", active != null ? active.toString() : null);
        fields.put("text5", description);
        fields.put("text6", systemPolicy != null ? systemPolicy.toString() : null);
        fields.values().removeIf(Objects::isNull);
        return fields;
    }

    /** DocumentMetadata.getSearchIndexFields */
    static Map<String, Object> document(String tenantId, String originalFileName, String category, String ownerId, String status,
                                        String contentType, String provider, String scanStatus, long sizeBytes, java.time.Instant createdAt,
                                        java.time.Instant retentionUntil) {
        Map<String, Object> fields = new HashMap<>();
        fields.put("ownerKey", tenantId);
        fields.put("text1", originalFileName);
        fields.put("text2", category);
        fields.put("text3", ownerId);
        fields.put("text4", status);
        fields.put("text5", contentType);
        fields.put("text6", provider);
        fields.put("text7", scanStatus);
        fields.put("number1", sizeBytes);
        if (createdAt != null) {
            fields.put("date1", createdAt.toString());
        }
        if (retentionUntil != null) {
            fields.put("date2", retentionUntil.toString());
        }
        fields.values().removeIf(Objects::isNull);
        return fields;
    }

    /** NotificationTemplate.getSearchIndexFields */
    static Map<String, Object> template(String tenantId, String name, String event, String channel, boolean active,
                                        String externalTemplateId, LocalDateTime createdAt, LocalDateTime updatedAt) {
        Map<String, Object> fields = new HashMap<>();
        fields.put("ownerKey", tenantId);
        fields.put("text1", name);
        fields.put("text2", event);
        fields.put("text3", channel);
        fields.put("text4", active ? "ACTIVE" : "INACTIVE");
        fields.put("text5", externalTemplateId);
        if (createdAt != null) {
            fields.put("date1", createdAt.atZone(ZoneOffset.UTC).toInstant().toString());
        }
        if (updatedAt != null) {
            fields.put("date2", updatedAt.atZone(ZoneOffset.UTC).toInstant().toString());
        }
        fields.values().removeIf(Objects::isNull);
        return fields;
    }

    /** matrimonial-api ProfileSearchSlots.of */
    static Map<String, Object> profile(String userId, String fullName, String gender, String reviewStatus, String city, String state,
                                       String country, String community, String religion, String education, String profession,
                                       String diet, String familyType, String maritalStatus, List<String> photoIds,
                                       java.time.LocalDate dateOfBirth, Integer heightCm, Long annualIncome) {
        Map<String, Object> slots = new java.util.LinkedHashMap<>();
        put(slots, "ownerKey", userId);
        put(slots, "text1", fullName);
        put(slots, "text2", gender);
        put(slots, "text3", reviewStatus);
        put(slots, "text4", city);
        put(slots, "text5", state);
        put(slots, "text6", country);
        put(slots, "text7", community);
        put(slots, "text8", religion);
        put(slots, "text9", education);
        put(slots, "text10", profession);
        put(slots, "text11", diet);
        put(slots, "text12", familyType);
        put(slots, "text13", maritalStatus);
        if (photoIds != null && !photoIds.isEmpty()) {
            put(slots, "text14", photoIds.get(0));
        }
        if (dateOfBirth != null) {
            slots.put("date1", dateOfBirth.atStartOfDay(ZoneOffset.UTC).toInstant().toString());
        }
        put(slots, "number1", heightCm);
        put(slots, "amount1", annualIncome);
        return slots;
    }

    private static void put(Map<String, Object> slots, String key, Object value) {
        if (value != null) {
            slots.put(key, value);
        }
    }
}
