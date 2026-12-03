package com.railcab.franchise.domain;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

import com.railcab.franchise.domain.FranchiseModels.AgentView;
import com.railcab.franchise.domain.FranchiseModels.FranchiseView;

/** Port to the franchises (owner, the applications with fee and agent limit) and to the agents placed in them; every call is limited to one organization. */
public interface FranchiseStore {

    /**
     * Saves a new franchise run by the owner.
     *
     * @throws FranchiseException (CONFLICT) when the organization already has a franchise with this code
     */
    default void insert(String tenantId, String franchiseId, String code, String ownerUserId) {
        insert(tenantId, franchiseId, code, ownerUserId, com.railcab.franchise.domain.onboarding.OnboardingStatus.ONBOARDED);
    }

    /**
     * Saves a new franchise run by the owner, in the given onboarding status (a franchise opened by an administrator starts
     * ONBOARDING).
     *
     * @throws FranchiseException (CONFLICT) when the organization already has a franchise with this code
     */
    void insert(String tenantId, String franchiseId, String code, String ownerUserId,
                com.railcab.franchise.domain.onboarding.OnboardingStatus onboardingStatus);

    /** Gives the franchise an application with its fee and agent places, for no particular place. */
    default void addApplication(String tenantId, String franchiseId, String applicationCode, int agentLimit, BigDecimal fee, String currency) {
        addApplication(tenantId, franchiseId, applicationCode, agentLimit, fee, currency, null);
    }

    /** Gives the franchise an application with its fee and agent places, and the place it covers ({@code locationId}, null for none). */
    void addApplication(String tenantId, String franchiseId, String applicationCode, int agentLimit, BigDecimal fee, String currency,
                        String locationId);

    /** Sets the place a franchise covers for an application it already has; false when the franchise does not have the application. */
    boolean setApplicationLocation(String tenantId, String franchiseId, String applicationCode, String locationId);

    /**
     * The code of the ACTIVE franchise of the organization that covers the place for the application, if any (a closed or
     * suspended franchise no longer holds a place). It first locks the place's row until the surrounding transaction ends, so two
     * parallel claims of one place cannot both see it free: call it in the transaction that then saves the claim.
     */
    Optional<String> holderOfPlaceForUpdate(String tenantId, String applicationCode, String locationId);
    /**
     * An ACTIVE franchise of the organization that holds, for the application, the place itself, a place that contains it (an
     * ancestor) or a place inside it (a descendant); the same place is reported before an ancestor, an ancestor before a
     * descendant. {@code ownFranchiseCode} (or null) is a franchise whose own holdings do not count. It first locks the place and
     * every place above it until the surrounding transaction ends, so a claim of a state and a claim of a district inside it
     * queue up and cannot both see the other free: call it in the transaction that then saves the claim.
     */
    Optional<PlaceHold> overlappingHolderForUpdate(String tenantId, String applicationCode, String locationId, String ownFranchiseCode);

    /** Changes the agent places and fee of an application of the franchise; false when the franchise does not have it. */
    boolean updateApplication(String tenantId, String franchiseId, String applicationCode, int agentLimit, BigDecimal fee);

    Optional<FranchiseView> find(String tenantId, String franchiseId);

    /** The franchise this one sits under, if any (whatever the parent's status). */
    Optional<String> parentOf(String tenantId, String franchiseId);

    /** The franchises directly under this one, by code. */
    List<String> childrenOf(String tenantId, String franchiseId);

    /** Every franchise below this one at any depth (not the franchise itself), by id; a damaged parent loop still ends. */
    List<String> descendantIds(String tenantId, String franchiseId);

    /** Puts the franchise under {@code parentFranchiseId}, or at the top when that is null; false when the franchise does not exist. */
    boolean setParent(String tenantId, String franchiseId, String parentFranchiseId);

    /** The franchise whatever its status (active, suspended or closed); {@link #find} sees only active ones. */
    Optional<FranchiseView> findAnyStatus(String tenantId, String franchiseId);

    /** As {@link #findAnyStatus}, locking the franchise's row until the surrounding transaction ends. */
    Optional<FranchiseView> findAnyStatusForUpdate(String tenantId, String franchiseId);

    /** Every franchise of the organization whatever its status, by code (administrator view). */
    List<FranchiseView> listAnyStatus(String tenantId);

    /** Sets the franchise's status (ACTIVE, SUSPENDED or CLOSED); false when the franchise does not exist. */
    boolean setStatus(String tenantId, String franchiseId, String status);

    /**
     * Takes an agent out of the franchise: the membership becomes REMOVED and the place is free again. False when the franchise has
     * no such active agent (an owner is never an agent row).
     */
    boolean removeAgent(String tenantId, String franchiseId, String memberId);

    /** As {@link #find}, locking the franchise's row until the surrounding transaction ends, so two adds cannot both take the last place. */
    Optional<FranchiseView> findForUpdate(String tenantId, String franchiseId);

    /** The franchise whatever its status (also a closed one): for what is owed to people after a franchise ends, such as payouts. */
    Optional<FranchiseView> findIncludingClosed(String tenantId, String franchiseId);

    /** Active franchises of the organization; only those of {@code ownerUserId} when it is given. */
    List<FranchiseView> list(String tenantId, String ownerUserId);

    /** Places a person in the franchise for an application, with the role they were given for it (null: the default agent role). */
    AgentView recordAgent(String tenantId, String franchiseId, String userId, String applicationCode, String roleCode,
                          String name, String email, String phone);

    /**
     * Reserves a place for a person whose login may not exist yet: a PENDING member that counts against the limit until
     * {@code ttl} has passed and is never shown as an agent. Reservations of this franchise and application that have expired
     * are removed first. Call it inside a transaction that holds {@link #findForUpdate}. {@code userId} is null for a login still to be made.
     *
     * @throws FranchiseException (CONFLICT) when the person (by login or email) already has or is reserving a place for this application
     */
    AgentView reservePlace(String tenantId, String franchiseId, String applicationCode, String userId, String roleCode,
                           String name, String email, String phone, Duration ttl);

    /** Turns a reservation into an active agent of the given login; false when the reservation is gone (expired and removed). */
    boolean confirmAgent(String tenantId, String memberId, String userId);

    /** Deletes a member whose onboarding could not be completed, which frees the place; false when there is no such member. */
    boolean discardAgent(String tenantId, String memberId);

    List<AgentView> agents(String tenantId, String franchiseId, int limit);

    /** True when the person (by login) is currently an agent of this franchise for this application. */
    boolean hasAgent(String tenantId, String franchiseId, String applicationCode, String userId);

    /**
     * True when the person (by login) has been placed in this franchise as an agent, whatever the franchise's or the placement's state
     * now: a person who has earned in a franchise keeps the right to be paid out of it. A place that was only reserved (onboarding not
     * completed) does not count.
     */
    boolean wasPlacedIn(String tenantId, String franchiseId, String userId);

    /** The members that use a place (ACTIVE) in the franchise, optionally for one application, by name; one page. */
    com.railcab.franchise.domain.Paging.Result<FranchiseModels.MemberRow> members(String tenantId, String franchiseId, String applicationCode,
                                                                                   com.railcab.franchise.domain.Paging.Query page);

    /** The active franchise with this code (ignoring case) in the organization. */
    Optional<FranchiseView> findByCode(String tenantId, String code);

    boolean codeExists(String tenantId, String code);

    /** How many franchise codes of the organization start with the prefix, to start looking for a free number there. */
    int countCodesWithPrefix(String tenantId, String prefix);

    /** An application of a franchise that covers no place (franchise_application.location_id is null). */
    record ApplicationWithoutPlace(String franchiseId, String franchiseCode, String franchiseStatus, String applicationCode) {
    }

    /**
     * The applications of the organization's franchises that are not closed and cover no place, by franchise code then application,
     * at most {@code limit} of them.
     */
    List<ApplicationWithoutPlace> applicationsWithoutPlace(String tenantId, int limit);

    /**
     * Ids of the active franchises the person owns plus those where they are an active agent, sorted. Drivers are not franchise
     * staff, so a driver membership never adds a franchise here.
     */
    List<String> franchiseIdsOf(String tenantId, String userId);

    /** The same franchises split into the ones the person owns and the ones where they are an active agent (each sorted). */
    FranchiseRoleIds roleFranchiseIdsOf(String tenantId, String userId);

    /**
     * Codes (upper case, sorted) of the applications taken by any active franchise of any organization. The only call that is not
     * limited to one organization: the franchise roles are platform-wide (they belong to no organization), so the repair of those
     * roles needs the applications of every organization. It returns codes only, never a franchise or a person.
     */
    List<String> applicationCodesInUse();
}
