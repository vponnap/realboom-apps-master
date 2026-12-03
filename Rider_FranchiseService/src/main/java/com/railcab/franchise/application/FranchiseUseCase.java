package com.railcab.franchise.application;

import java.util.List;
import java.util.Optional;

import com.railcab.franchise.domain.FranchiseModels.AddAgentCommand;
import com.railcab.franchise.domain.FranchiseModels.AgentView;
import com.railcab.franchise.domain.FranchiseModels.ApplicationTerms;
import com.railcab.franchise.domain.FranchiseModels.CreateFranchiseCommand;
import com.railcab.franchise.domain.FranchiseModels.FranchiseView;

/**
 * Franchises: one owner's business, with one code, that takes one or more applications. For each application an
 * administrator sets the fee and the number of agent places; the franchise's total is their sum. The organization always
 * comes from the caller's token.
 */
public interface FranchiseUseCase {

    /** Opens a franchise (administrator): generates its code, makes its owner, links its applications. */
    FranchiseView create(String tenantId, String actor, CreateFranchiseCommand command);

    /** The active franchise with this code in the organization, for other services that link a customer or driver to it. */
    Optional<FranchiseView> byCode(String tenantId, String code);

    /** The franchise with this id in the organization (any status), for services that book money against it. */
    Optional<FranchiseView> byId(String tenantId, String franchiseId);

    /** Ids of the active franchises the person owns plus those where they are an active agent, sorted: the {@code franchiseIds} claim of their token. */
    List<String> franchiseIdsOf(String tenantId, String userId);

    /** The same franchises split into the ones the person owns and the ones where they are an active agent: the owned and agent claims of their token. */
    com.railcab.franchise.domain.FranchiseRoleIds roleFranchiseIdsOf(String tenantId, String userId);

    /** Every franchise of the organization (administrator). */
    List<FranchiseView> listAll(String tenantId);

    /** One franchise of the organization, whatever its status, with its owner's name (administrator). */
    FranchiseView get(String tenantId, String franchiseId);

    /**
     * Suspends, reactivates or closes a franchise (administrator). A suspended or closed franchise releases the places it covered and
     * can add no agents. Reactivating takes the places back and is refused (CONFLICT) when another active franchise now covers one;
     * closing is final.
     *
     * @param status ACTIVE, SUSPENDED or CLOSED, in any case
     */
    FranchiseView setStatus(String tenantId, String actor, String franchiseId, String status);

    /** Takes an agent out of a franchise the caller owns, which frees the place; the person's earnings stay payable. */
    void removeAgent(String tenantId, String callerUserId, String franchiseId, String memberId);

    /** Takes an agent out of any active franchise of the organization (administrator); the place is freed, earnings stay payable. */
    void removeAgentAsAdmin(String tenantId, String actor, String franchiseId, String memberId);

    /** The franchises the caller owns. */
    List<FranchiseView> listMine(String tenantId, String callerUserId);

    /** Gives an existing franchise another application (administrator). */
    FranchiseView addApplication(String tenantId, String actor, String franchiseId, ApplicationTerms terms);

    /** Changes an application's agent places and fee (administrator); places cannot go below the agents already placed. */
    FranchiseView updateApplication(String tenantId, String franchiseId, ApplicationTerms terms);

    /** The agents of a franchise the caller owns. */
    List<AgentView> agents(String tenantId, String callerUserId, String franchiseId);

    /** The owner asks the administrator for more agent places in one application; nothing changes until an administrator raises the limit. */
    void requestMoreAgents(String tenantId, String callerUserId, String franchiseId, String applicationCode, int agents, String note);

    /** Adds an agent for one application of a franchise the caller owns, while that application has a place free. */
    AgentView addAgent(String tenantId, String actor, String franchiseId, AddAgentCommand command);

    /** Adds an agent to any active franchise of the organization (administrator), with the same checks as the owner's add. */
    AgentView addAgentAsAdmin(String tenantId, String actor, String franchiseId, AddAgentCommand command);
}
