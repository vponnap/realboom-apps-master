package com.railcab.franchise.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

import com.railcab.franchise.domain.FranchiseRolePrivileges;
import com.railcab.franchise.domain.deal.AgentDealSettings;
import com.railcab.franchise.domain.deal.PayoutCycle;

class AgentDealPropertiesTest {

    @Test
    void settingsCarryTheGivenBoundsNoticeAndPayoutDefaults() {
        AgentDealSettings s = new AgentDealProperties(1000, 2000, 7, BigDecimal.ZERO, BigDecimal.ZERO, PayoutCycle.MONTHLY).toSettings();

        assertThat(s.minRateBp()).isEqualTo(1000);
        assertThat(s.maxRateBp()).isEqualTo(2000);
        assertThat(s.noticeDays()).isEqualTo(7);
        assertThat(s.defaultPayoutCycle()).isEqualTo(PayoutCycle.MONTHLY);
    }

    @Test
    void boundsTheWrongWayRoundFailAtStartUp() {
        assertThatThrownBy(() -> new AgentDealProperties(2000, 1000, 7, BigDecimal.ZERO, BigDecimal.ZERO, PayoutCycle.MONTHLY).toSettings())
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void onlyTheAgentRoleCarriesTheSelfReadAndOnlyTheOwnerRoleTheOwnerCalls() {
        assertThat(FranchiseRolePrivileges.AGENT).contains("FRANCHISE_AGENT_DEAL_MINE_READ").doesNotContain("FRANCHISE_AGENT_DEAL_UPDATE", "FRANCHISE_AGENT_DEAL_READ");
        assertThat(FranchiseRolePrivileges.OWNER).contains("FRANCHISE_AGENT_DEAL_UPDATE", "FRANCHISE_AGENT_DEAL_READ", "FRANCHISE_AGENT_DEAL_MINE_READ");
        // an agent lists the franchises they work in, to pick one when asking for a payout
        assertThat(FranchiseRolePrivileges.AGENT).contains("FRANCHISE_MINE_LIST").doesNotContain("FRANCHISE_LIST", "FRANCHISE_AGENT_LIST", "FRANCHISE_MEMBER_LIST");
        // both roles hold the person's own in-app notifications, so the bell and the live connection work for them
        assertThat(FranchiseRolePrivileges.AGENT).contains("NMS_IN_APP_NOTIFICATION_LIST", "NMS_IN_APP_NOTIFICATION_UNREAD_COUNT",
                "NMS_IN_APP_NOTIFICATION_MARK_READ", "NMS_IN_APP_NOTIFICATION_MARK_ALL_READ", "NMS_IN_APP_WS_CONNECT");
        assertThat(FranchiseRolePrivileges.OWNER).containsAll(FranchiseRolePrivileges.AGENT.stream().filter(n -> n.startsWith("NMS_")).toList());
    }
}
