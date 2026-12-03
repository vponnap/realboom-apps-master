package com.rider.workflowservice.service;

import com.rider.workflowservice.security.AuthPrincipal;

import java.util.List;
import java.util.Map;

/**
 * Who may act on a task. The rule, in order:
 * <ol>
 *   <li>A backend service (Onboarding's Approve / Reject buttons call in as one) and a SUPER_ADMIN may
 *       always act.</li>
 *   <li>A task with an assignee is for that user only.</li>
 *   <li>A task offered to candidate users and/or candidate groups is for those users, or for anyone
 *       holding one of those UAM roles (a group is a UAM role code).</li>
 *   <li>A task with none of these is open to every caller, as before.</li>
 * </ol>
 */
public final class TaskAccess {

    private TaskAccess() {
    }

    public static boolean canAct(AuthPrincipal caller, String assignee, List<String> candidateUsers,
                                 List<String> candidateGroups) {
        if (caller == null) {
            return false;
        }
        if (caller.isService() || caller.isElevated()) {
            return true;
        }
        if (assignee != null && !assignee.isBlank()) {
            return assignee.equals(caller.userId());
        }
        boolean hasUsers = candidateUsers != null && !candidateUsers.isEmpty();
        boolean hasGroups = candidateGroups != null && !candidateGroups.isEmpty();
        if (!hasUsers && !hasGroups) {
            return true;
        }
        return (hasUsers && candidateUsers.contains(caller.userId()))
                || (hasGroups && candidateGroups.stream().anyMatch(caller.allRoles()::contains));
    }

    /** Whether a person (not a service) may take an unassigned task for themselves. */
    public static boolean canClaim(AuthPrincipal caller, String assignee, List<String> candidateUsers,
                                   List<String> candidateGroups) {
        if (caller == null || caller.isService() || caller.userId() == null || caller.userId().isBlank()) {
            return false;
        }
        if (assignee != null && !assignee.isBlank()) {
            return assignee.equals(caller.userId());
        }
        return canAct(caller, null, candidateUsers, candidateGroups);
    }

    /**
     * The four-eyes rule: when the instance variable {@code fourEyes} is true, the user whose id equals {@code makerId}
     * may not claim, decide or be assigned the instance's tasks. It applies to every person, a SUPER_ADMIN included
     * (it is checked on top of {@link #canAct}); only a backend service, which has no person behind it, is exempt.
     *
     * @param caller    who is acting
     * @param variables the instance's variables (may be null)
     * @return true when {@code caller} is the maker of a four-eyes instance
     */
    public static boolean isBarredByFourEyes(AuthPrincipal caller, Map<String, Object> variables) {
        if (caller == null || caller.isService() || variables == null || caller.userId() == null || caller.userId().isBlank()) {
            return false;
        }
        return isFourEyes(variables) && caller.userId().equals(makerOf(variables));
    }

    /** Whether the variables switch the four-eyes rule on ({@code fourEyes} is true, as a boolean or as text). */
    public static boolean isFourEyes(Map<String, Object> variables) {
        Object flag = variables == null ? null : variables.get(FourEyesConstants.VAR_FOUR_EYES);
        return Boolean.TRUE.equals(flag) || (flag != null && "true".equalsIgnoreCase(flag.toString().trim()));
    }

    /** The maker's user id from the variables, or null. */
    public static String makerOf(Map<String, Object> variables) {
        Object maker = variables == null ? null : variables.get(FourEyesConstants.VAR_MAKER_ID);
        return maker == null || maker.toString().isBlank() ? null : maker.toString().trim();
    }
}
