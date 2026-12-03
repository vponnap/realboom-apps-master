package com.railcab.franchise.application;

import java.util.List;

import com.railcab.franchise.domain.FranchiseModels.ApplicationView;
import com.railcab.franchise.domain.FranchiseModels.MemberRow;
import com.railcab.franchise.domain.Paging;

/** The members of a franchise the caller owns, with how many places are used of how many ("N of max agents"). */
public interface MemberQueryUseCase {

    /**
     * @param applications the places per application: {@code agentCount} used of {@code agentLimit}
     * @param members      one page of the members that use a place
     */
    record MemberList(String franchiseId, int totalAgentLimit, int totalAgentCount, List<ApplicationView> applications,
                      Paging.Result<MemberRow> members) {
    }

    /**
     * @param applicationCode only the members of this application; all when null or blank
     * @throws com.railcab.franchise.domain.FranchiseException (NOT_FOUND) when the franchise does not exist or is not the caller's
     */
    MemberList members(String tenantId, String callerUserId, String franchiseId, String applicationCode, Paging.Query page);

    /**
     * The same list for an administrator, for any franchise of the organization whatever its status; who may call it is decided by
     * the gateway's privilege, so no ownership is checked here.
     *
     * @throws com.railcab.franchise.domain.FranchiseException (NOT_FOUND) when the organization has no such franchise
     */
    MemberList membersAsAdmin(String tenantId, String franchiseId, String applicationCode, Paging.Query page);
}
