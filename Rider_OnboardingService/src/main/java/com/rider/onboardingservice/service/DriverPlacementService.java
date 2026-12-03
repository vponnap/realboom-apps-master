package com.rider.onboardingservice.service;

import com.rider.onboardingservice.dto.SubmissionResponse;
import com.rider.onboardingservice.exception.NotFoundException;
import com.rider.onboardingservice.exception.OnboardingException;
import com.rider.onboardingservice.integration.franchise.DriverFranchise;
import com.rider.onboardingservice.integration.franchise.FranchiseDriverClient;
import com.rider.onboardingservice.integration.franchise.FranchiseOption;
import com.rider.onboardingservice.integration.provisioning.ApplicationProvisioningConstants;
import com.rider.onboardingservice.security.AuthPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Places a driver submission in an organization and, optionally, one of its franchises (a driver with none is company-run):
 * the franchises offered to an applicant or a staff member, the check of a chosen franchise with Rider_FranchiseService,
 * and the submissions staff and franchise owners start for a driver.
 *
 * <p>The organization always comes from UAM (a public applicant's code) or from the caller's token (staff, owners), never
 * from a request body. A franchise is accepted only when Franchise says it is an active franchise of that organization with
 * the driver application; a Franchise that cannot answer is a 503, never a franchise silently dropped.
 */
@Service
@RequiredArgsConstructor
public class DriverPlacementService {

    private static final Pattern FRANCHISE_ID = Pattern.compile(DriverPlacementConstants.FRANCHISE_ID_PATTERN);

    private final SubmissionOrganizationResolver organizationResolver;
    private final FranchiseDriverClient franchises;
    private final OnboardingSubmissionService submissions;

    /**
     * The franchises a public applicant of {@code typeCode} may join, in the organization chosen by its public code (or the
     * only eligible one). Empty when no organization is eligible. Only public franchise data is returned.
     */
    public List<FranchiseOption> publicFranchiseOptions(String typeCode, String organizationCode) {
        requireRiderType(typeCode);
        String tenantId = organizationResolver.resolveForFranchiseOptions(typeCode, organizationCode);
        return tenantId == null ? List.of() : franchises.driverFranchiseOptions(tenantId);
    }

    /** The franchises of the caller's own organization (its token), for a staff member onboarding a driver. */
    public List<FranchiseOption> staffFranchiseOptions(AuthPrincipal caller) {
        return franchises.driverFranchiseOptions(requireTenant(caller));
    }

    /**
     * Checks a franchise chosen for a new submission.
     *
     * @param tenantId    the organization already resolved for the submission, or null
     * @param franchiseId the chosen franchise, or null/blank for none
     * @return the franchise id to store, or null when none was chosen
     */
    public String validatedFranchise(String typeCode, String tenantId, String franchiseId) {
        if (!StringUtils.hasText(franchiseId)) {
            return null;
        }
        requireRiderType(typeCode);
        if (!StringUtils.hasText(tenantId)) {
            throw new OnboardingException(DriverPlacementConstants.MSG_FRANCHISE_NEEDS_ORGANIZATION);
        }
        return lookUp(tenantId, franchiseId)
                .orElseThrow(() -> new OnboardingException(DriverPlacementConstants.MSG_FRANCHISE_NOT_AVAILABLE))
                .franchiseId();
    }

    /** A driver submission a staff member starts in their own organization, optionally in one of its franchises. */
    public SubmissionResponse createForStaff(AuthPrincipal caller, String franchiseId) {
        String tenantId = requireTenant(caller);
        String franchise = validatedFranchise(ApplicationProvisioningConstants.DRIVER_TYPE, tenantId, franchiseId);
        return submissions.create(ApplicationProvisioningConstants.DRIVER_TYPE, null, tenantId, franchise);
    }

    /**
     * A driver submission a franchise owner starts in their own franchise. A franchise that is not the caller's (or not an
     * active driver franchise of the caller's organization) is answered as not found, so its existence is not revealed.
     */
    public SubmissionResponse createForOwner(AuthPrincipal caller, String franchiseId) {
        if (!StringUtils.hasText(franchiseId)) {
            throw new OnboardingException(DriverPlacementConstants.MSG_FRANCHISE_REQUIRED);
        }
        String tenantId = requireTenant(caller);
        DriverFranchise franchise = lookUp(tenantId, franchiseId)
                .filter(found -> StringUtils.hasText(caller.userId()) && caller.userId().equals(found.ownerUserId()))
                .orElseThrow(() -> new NotFoundException(DriverPlacementConstants.MSG_FRANCHISE_NOT_FOUND));
        return submissions.create(ApplicationProvisioningConstants.DRIVER_TYPE, null, tenantId, franchise.franchiseId());
    }

    private java.util.Optional<DriverFranchise> lookUp(String tenantId, String franchiseId) {
        String id = franchiseId.trim();
        if (!FRANCHISE_ID.matcher(id).matches()) {
            throw new OnboardingException(DriverPlacementConstants.MSG_FRANCHISE_INVALID);
        }
        return franchises.driverFranchise(tenantId, id);
    }

    private static void requireRiderType(String typeCode) {
        if (!ApplicationProvisioningConstants.isRiderApplicationType(typeCode)) {
            throw new OnboardingException(DriverPlacementConstants.MSG_TYPE_NOT_DRIVER);
        }
    }

    private static String requireTenant(AuthPrincipal caller) {
        if (caller == null || !StringUtils.hasText(caller.tenantId())) {
            throw new OnboardingException(DriverPlacementConstants.MSG_NO_ORGANIZATION);
        }
        return caller.tenantId().trim();
    }
}
