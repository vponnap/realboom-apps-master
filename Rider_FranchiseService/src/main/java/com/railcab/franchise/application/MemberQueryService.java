package com.railcab.franchise.application;

import org.springframework.stereotype.Service;

import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.FranchiseModels.FranchiseView;
import com.railcab.franchise.domain.FranchiseStore;
import com.railcab.franchise.domain.Paging;

/** Lists franchise members from the existing {@code franchise_member} data. A missing franchise and one owned by someone else are answered alike. */
@Service
public class MemberQueryService implements MemberQueryUseCase {

    private final FranchiseStore franchises;

    public MemberQueryService(FranchiseStore franchises) {
        this.franchises = franchises;
    }

    @Override
    public MemberList members(String tenantId, String callerUserId, String franchiseId, String applicationCode, Paging.Query page) {
        FranchiseView franchise = franchises.find(tenantId, franchiseId).orElseThrow(() -> FranchiseException.notFound("Franchise not found: " + franchiseId));
        if (callerUserId == null || !callerUserId.equals(franchise.ownerUserId())) {
            throw FranchiseException.notFound("Franchise not found: " + franchiseId);
        }
        return list(tenantId, franchise, applicationCode, page);
    }

    @Override
    public MemberList membersAsAdmin(String tenantId, String franchiseId, String applicationCode, Paging.Query page) {
        FranchiseView franchise = franchises.findAnyStatus(tenantId, franchiseId)
                .orElseThrow(() -> FranchiseException.notFound("Franchise not found: " + franchiseId));
        return list(tenantId, franchise, applicationCode, page);
    }

    private MemberList list(String tenantId, FranchiseView franchise, String applicationCode, Paging.Query page) {
        String app = applicationCode == null || applicationCode.isBlank() ? "" : applicationCode.trim().toUpperCase(java.util.Locale.ROOT);
        return new MemberList(franchise.unitId(), franchise.totalAgentLimit(), franchise.totalAgentCount(), franchise.applications(),
                franchises.members(tenantId, franchise.unitId(), app, page));
    }
}
