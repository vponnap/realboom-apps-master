package com.matrimonial.api.repository;

import com.matrimonial.api.domain.franchise.FranchiseMatrimonyEnums;
import com.matrimonial.api.domain.franchise.FranchiseProposal;
import com.matrimonial.api.domain.franchise.ProposalStage;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Port for broker-led proposals. Every read is limited to an organization. */
public interface FranchiseProposalRepository {
    FranchiseProposal save(FranchiseProposal proposal);

    Optional<FranchiseProposal> findByIdAndTenantId(String id, String tenantId);

    /** Up to {@code limit} proposals whose commission posting is in this state, oldest change first (every organization; for the background retry). */
    List<FranchiseProposal> findByCommissionStatus(FranchiseMatrimonyEnums.CommissionStatus status, int limit);

    /** Up to {@code limit} proposals at MEETING_SET whose meeting is between {@code from} and {@code to} and not yet reminded (every organization; for the background reminder). */
    List<FranchiseProposal> findMeetingsDue(java.time.Instant from, java.time.Instant to, int limit);

    /** Up to {@code limit} customer requests still at REQUESTED whose first-response time passed before {@code now} and whose agents were not yet told. */
    List<FranchiseProposal> findFirstResponseOverdue(java.time.Instant now, int limit);

    /**
     * Up to {@code limit} proposals created at or after {@code since}, newest first. With franchise ids, only proposals one of whose two
     * sides is in those franchises; with none, every proposal of the organization.
     */
    List<FranchiseProposal> findCreatedSince(String tenantId, Collection<String> franchiseIds, java.time.Instant since, int limit);

    /** Up to {@code limit} proposals (finished ones included) in which any of these profiles is a side, within one organization. */
    List<FranchiseProposal> findInvolving(String tenantId, Collection<String> profileIds, int limit);

    /** The proposals between the two profiles, in either order (finished ones included). */
    List<FranchiseProposal> findBetween(String tenantId, String profileId, String otherProfileId);

    /**
     * One page, newest first.
     *
     * @param franchiseIds limits the page to these franchises; empty means every franchise of the organization
     * @param profileId    only proposals this profile is a side of, or null
     * @param stage        only this stage, or null
     */
    Page<FranchiseProposal> search(String tenantId, Collection<String> franchiseIds, String profileId, ProposalStage stage, Pageable pageable);
}
