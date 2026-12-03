package com.railcab.franchise.domain.demand;

import java.time.Instant;

import com.railcab.franchise.domain.Paging;

/** The organization's demand votes. Every method is for one organization; one organization never sees another's votes. */
public interface DemandVoteStore {

    /** A vote to record. */
    record Vote(String tenantId, String locationId, String applicationCode, String userId, DemandIntent intent, Instant at) {
    }

    /**
     * The planning view's filter: one application, the places under {@code parentId} (the top places when null), votes cast in
     * {@code [from, to)} (either end open when null).
     */
    record Filter(String applicationCode, String parentId, Instant from, Instant to) {
    }

    /**
     * One place of the planning view: its votes and those of every place below it, by intent, and the code of the active
     * franchise covering it (the place or one above it), null when none does.
     */
    record PlaceDemand(String locationId, String code, String name, String type, long total, long customers, long providers,
                       long partners, String coveringFranchiseCode) {

        public boolean covered() {
            return coveringFranchiseCode != null;
        }
    }

    /** Records the vote; false when the person had already voted for the place and application (nothing changes). */
    boolean record(Vote vote);

    /**
     * Detaches a person from their votes in every organization (their account was deleted): each vote keeps counting, but its
     * person is replaced by an anonymous id that leads back to nobody. Repeating it changes nothing.
     *
     * @return how many votes were detached
     */
    int eraseVoter(String userId);

    /** The places under the filter's parent that have votes, most votes first, paged. */
    Paging.Result<PlaceDemand> summary(String tenantId, Filter filter, Paging.Query paging);

    /** The code of the organization's active franchise covering the place (or a place above it) for the application, if any. */
    java.util.Optional<String> coveringFranchise(String tenantId, String applicationCode, String locationId);
}
