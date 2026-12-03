package com.matrimonial.api.service.identity;

import com.matrimonial.api.util.SecurityConstants;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.User;
import com.matrimonial.api.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Objects;

/**
 * Members only meet members of their own organization: a profile of another organization cannot be searched, opened, favoured or
 * sent an interest, and looks exactly like a profile that does not exist. Two accounts are in the same organization when both
 * have the same tenant, or neither has one yet (an account not seen with an organization since organizations were introduced).
 */
@Service
@RequiredArgsConstructor
public class OrganizationVisibility {

    private final UserRepository userRepository;
    private final com.matrimonial.api.repository.ProfileRepository profileRepository;

    /** The organization of an account, or null when it has none (or does not exist). */
    public String tenantOf(String userId) {
        return userId == null ? null : userRepository.findById(userId).map(User::getTenantId).orElse(null);
    }

    /** True when both accounts are in the same organization. */
    public boolean sameOrganization(String userId, String otherUserId) {
        return Objects.equals(blankToNull(tenantOf(userId)), blankToNull(tenantOf(otherUserId)));
    }

    /**
     * True when the profile's owner is in the same organization as the viewer and, when the signed-in caller belongs to a
     * franchise, is a customer of one of the caller's franchises.
     */
    public boolean canSee(String viewerUserId, Profile profile) {
        return profile != null && sameOrganization(viewerUserId, profile.getUserId()) && callerFranchiseAllows(profile.getUserId());
    }

    /**
     * True when the profile's owner is in {@code tenant} (a viewer's organization read once, for filtering a list) and, when the
     * signed-in caller belongs to a franchise, is a customer of one of the caller's franchises.
     */
    public boolean inTenant(String tenant, Profile profile) {
        return profile != null && Objects.equals(blankToNull(tenant), blankToNull(tenantOf(profile.getUserId())))
                && callerFranchiseAllows(profile.getUserId());
    }

    /**
     * The franchises the signed-in caller is limited to, or empty when the caller is not limited: a person in no franchise, a
     * trusted service, and code outside a request. The ids come from the verified token, never from a request.
     */
    /** The signed-in caller's user id, or null outside a request or for a trusted service. */
    public String callerUserId() {
        var authentication = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        return authentication == null || isService(authentication) ? null : authentication.getName();
    }

    /** True when the signed-in caller only works as an agent in their franchises and owns none (limited to the customers they manage). */
    public boolean callerIsAgentOnly() {
        var authentication = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && !isService(authentication) && CallerFranchises.agentOnly(authentication);
    }

    public java.util.List<String> callerFranchises() {
        var authentication = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || isService(authentication)) {
            return java.util.List.of();
        }
        return CallerFranchises.of(authentication);
    }

    /**
     * True when the signed-in caller may reach this account as far as franchises go: the caller is in no franchise (not limited),
     * or the account is the caller's own, or it is a customer whose franchise is one of the caller's. A customer without a
     * franchise, or in another one, is not reachable by a franchise person.
     */
    public boolean callerFranchiseAllows(String userId) {
        var authentication = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || isService(authentication)) {
            return true;
        }
        java.util.List<String> franchises = CallerFranchises.of(authentication);
        if (franchises.isEmpty()) {
            return true;
        }
        if (userId == null) {
            return false;
        }
        if (userId.equals(authentication.getName())) {
            return true;
        }
        return userRepository.findById(userId).map(User::getFranchiseId).filter(franchises::contains).isPresent();
    }

    private static boolean isService(org.springframework.security.core.Authentication authentication) {
        return authentication.getAuthorities().stream().anyMatch(a -> SecurityConstants.SERVICE_AUTHORITY.equals(a.getAuthority()));
    }

    /**
     * True when the signed-in caller (the request's own token) may reach this account: it is in the caller's organization. A
     * trusted service caller, and code running outside a request, are not limited. Used by the operations screens, where the
     * caller is staff of one organization and must not list or change another organization's members.
     */
    public boolean callerCanSeeUser(String userId) {
        var authentication = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || authentication.getAuthorities().stream().anyMatch(a -> SecurityConstants.SERVICE_AUTHORITY.equals(a.getAuthority()))) {
            return true;
        }
        return Objects.equals(blankToNull(CallerTenant.of(authentication)), blankToNull(tenantOf(userId))) && callerFranchiseAllows(userId);
    }

    /**
     * The organization the signed-in caller is limited to, or empty when the caller is not limited (a trusted service, or code
     * outside a request). A user without an organization is limited to the accounts that have none: the value is then "".
     */
    public java.util.Optional<String> restrictedTenant() {
        var authentication = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || authentication.getAuthorities().stream().anyMatch(a -> SecurityConstants.SERVICE_AUTHORITY.equals(a.getAuthority()))) {
            return java.util.Optional.empty();
        }
        String tenant = blankToNull(CallerTenant.of(authentication));
        return java.util.Optional.of(tenant == null ? "" : tenant);
    }

    /**
     * True when the signed-in caller may see something that belongs to {@code tenant} (null or blank = no organization). A trusted
     * service and code outside a request see everything; staff see their own organization's items only.
     */
    public boolean callerCanSeeTenant(String tenant) {
        var restricted = restrictedTenant();
        return restricted.isEmpty() || Objects.equals(restricted.get(), tenant == null ? "" : tenant.trim());
    }

    /** As {@link #callerCanSeeUser(String)} for a profile (its owner). */
    public boolean callerCanSee(Profile profile) {
        return profile != null && callerCanSeeUser(profile.getUserId());
    }

    /** As {@link #callerCanSee(Profile)} for a profile id; false when the profile does not exist. */
    public boolean callerCanSeeProfileId(String profileId) {
        return profileId != null && profileRepository.findById(profileId).map(this::callerCanSee).orElse(false);
    }

    /** The page without the items the caller may not see; the total is reduced by what was left out. */
    public <T> org.springframework.data.domain.Page<T> keepVisible(org.springframework.data.domain.Page<T> page,
            org.springframework.data.domain.Pageable pageable, java.util.function.Predicate<T> visible) {
        java.util.List<T> kept = page.getContent().stream().filter(visible).toList();
        long hidden = page.getNumberOfElements() - kept.size();
        return hidden == 0 ? page : new org.springframework.data.domain.PageImpl<>(kept, pageable, Math.max(0, page.getTotalElements() - hidden));
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
