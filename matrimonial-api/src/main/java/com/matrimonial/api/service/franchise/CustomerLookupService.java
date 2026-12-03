package com.matrimonial.api.service.franchise;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.ProfileSearchCriteria;
import com.matrimonial.api.domain.User;
import com.matrimonial.api.domain.franchise.FranchiseBiodata;
import com.matrimonial.api.dto.franchise.CustomerLookupResponse;
import com.matrimonial.api.repository.FranchiseBiodataRepository;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.service.engagement.CustomerAgentDirectory;
import com.matrimonial.api.service.identity.OrganizationVisibility;
import com.matrimonial.api.util.AgeCalculator;
import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

/**
 * Finds customers of the caller's organization by name, whatever franchise they are in, so an agent can pick the other side of a
 * proposal that crosses franchises. Only approved profiles of the same organization are offered, and only name, city, age,
 * franchise, whether consent to be shown is recorded, and the customer's own agent (the person to call). No customer contact details.
 */
@Service
@RequiredArgsConstructor
public class CustomerLookupService {

    /** Shortest search text accepted; a shorter one would list the whole organization. */
    public static final int MIN_QUERY_LENGTH = 2;
    /** Largest page of matches. */
    public static final int MAX_PAGE_SIZE = 20;

    private final ProfileRepository profiles;
    private final UserRepository users;
    private final FranchiseBiodataRepository biodata;
    private final CustomerAgentDirectory agents;
    private final OrganizationVisibility visibility;

    public Page<CustomerLookupResponse> search(String tenantId, String query, Pageable pageable) {
        Pageable capped = PageRequest.of(pageable.getPageNumber(), Math.min(pageable.getPageSize(), MAX_PAGE_SIZE));
        if (query == null || query.trim().length() < MIN_QUERY_LENGTH) {
            return new PageImpl<>(List.of(), capped, 0);
        }
        ProfileSearchCriteria criteria = ProfileSearchCriteria.builder()
                .fullNameContains(query.trim())
                .reviewStatus(DomainEnums.ReviewStatus.APPROVED)
                .build();
        Page<Profile> found = profiles.search(criteria, capped);
        // The organization is checked on the owning account, not on the caller's franchises: the other side may be anyone's customer.
        List<CustomerLookupResponse> rows = found.getContent().stream()
                .filter(profile -> Objects.equals(blankToNull(tenantId), blankToNull(visibility.tenantOf(profile.getUserId()))))
                .map(this::toResponse)
                .toList();
        long hidden = found.getNumberOfElements() - rows.size();
        return new PageImpl<>(rows, capped, Math.max(0, found.getTotalElements() - hidden));
    }

    private CustomerLookupResponse toResponse(Profile profile) {
        User owner = users.findById(profile.getUserId()).orElse(null);
        boolean consent = biodata.findByProfileId(profile.getId()).map(FranchiseBiodata::hasConsent).orElse(false);
        return new CustomerLookupResponse(profile.getId(), profile.getFullName(), profile.getCity(), AgeCalculator.age(profile.getDateOfBirth()),
                owner == null ? null : blankToNull(owner.getFranchiseId()), consent, agents.agentOf(profile.getUserId()).orElse(null));
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
