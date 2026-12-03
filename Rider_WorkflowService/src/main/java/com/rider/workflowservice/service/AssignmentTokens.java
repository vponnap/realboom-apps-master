package com.rider.workflowservice.service;

/**
 * How a step names who may take it, in {@code flowable:candidateGroups}:
 * <ul>
 *   <li>a plain value is a UAM role code: everyone holding the role;</li>
 *   <li>{@code dept:<code>} is a department of the organization, by its code in the org builder: everyone placed in it or in a
 *       department below it. When a step opens, the engine rewrites it to {@code dept:<organization>:<code>}, so two
 *       organizations with a department of the same code never see each other's tasks.</li>
 * </ul>
 * UAM groups no longer exist, so the old {@code group:<code>} form is refused when a definition is deployed.
 */
public final class AssignmentTokens {

    /** Prefix the retired UAM groups used in a candidate-group value. */
    static final String RETIRED_GROUP_PREFIX = "group:";
    public static final String DEPARTMENT_PREFIX = "dept:";
    private static final char SEPARATOR = ':';

    private AssignmentTokens() {
    }

    /** True for a value in the retired {@code group:<code>} form, which no longer names anybody. */
    public static boolean isRetiredGroup(String candidateGroup) {
        return candidateGroup != null && candidateGroup.trim().startsWith(RETIRED_GROUP_PREFIX);
    }

    public static boolean isDepartment(String candidateGroup) {
        return candidateGroup != null && candidateGroup.trim().startsWith(DEPARTMENT_PREFIX);
    }

    /** The department code in either form: {@code dept:SALES} or {@code dept:<organization>:SALES}. */
    public static String departmentCode(String token) {
        String rest = token.trim().substring(DEPARTMENT_PREFIX.length());
        int at = rest.indexOf(SEPARATOR);
        return at < 0 ? rest : rest.substring(at + 1);
    }

    /** The organization in a qualified token, or null for the plain {@code dept:<code>} the author wrote. */
    public static String departmentOrganization(String token) {
        String rest = token.trim().substring(DEPARTMENT_PREFIX.length());
        int at = rest.indexOf(SEPARATOR);
        return at < 0 ? null : rest.substring(0, at);
    }

    /** The token for a department of one organization: {@code dept:<organization>:<code>}. */
    public static String departmentToken(String organizationId, String code) {
        return DEPARTMENT_PREFIX + organizationId + SEPARATOR + code;
    }
}
