package com.railcab.franchise.adapter.out.wallet;


import com.railcab.franchise.common.money.Money;
import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.railcab.franchise.domain.commission.CommissionParty;
import com.railcab.franchise.domain.commission.WalletPosting.Share;

/** The share as the wallet's internal contract reads it: the plan details are sent when known and left out otherwise. */
class WalletPostingClientBodyTest {

    @Test
    void sendsPartyAmountWithTwoDecimalsAndThePlanWhenKnown() {
        Map<String, Object> body = WalletPostingClient.shareBody(new Share("owner-1", CommissionParty.OWNER, new BigDecimal("2965"), "plan-9", 4));

        assertThat(body).containsEntry("userId", "owner-1").containsEntry("party", "OWNER").containsEntry("amount", new Money("INR", new BigDecimal("2965.00")))
                .containsEntry("planId", "plan-9").containsEntry("planVersion", 4);
    }

    @Test
    void leavesThePlanOutWhenItIsNotKnownSoOlderWalletsStillAcceptTheCall() {
        Map<String, Object> body = WalletPostingClient.shareBody(new Share("agent-1", CommissionParty.AGENT, new BigDecimal("848.00")));

        assertThat(body).containsOnlyKeys("userId", "party", "amount");
    }

    @Test
    void aShareIsSentInItsOwnCurrency() {
        Map<String, Object> body = WalletPostingClient.shareBody(new Share("owner-1", CommissionParty.OWNER, new BigDecimal("10"), null, null, "aed"));

        assertThat(body).containsEntry("amount", new Money("AED", new BigDecimal("10.00")));
    }

    @Test
    void anAmountReadBackMayBeTheMoneyObjectOrALegacyNumber() throws Exception {
        com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();
        assertThat(WalletPostingClient.amount(mapper.readTree("{\"code\":\"INR\",\"value\":12.5}"))).isEqualByComparingTo("12.50");
        assertThat(WalletPostingClient.amount(mapper.readTree("12.5"))).isEqualByComparingTo("12.50");
        assertThat(WalletPostingClient.amount(mapper.readTree("\"7\""))).isEqualByComparingTo("7");
        assertThat(WalletPostingClient.amount(mapper.readTree("{}").path("missing"))).isEqualByComparingTo("0");
    }

    @Test
    void aSaleRefundNamesTheSaleTheRefundAndEveryPartInTheSalesCurrency() {
        Map<String, Object> body = WalletPostingClient.saleRefundBody(new com.railcab.franchise.domain.commission.WalletPosting.SaleRefund(
                "MATRIMONY", "sale-1", "refund-1", new BigDecimal("100"), java.util.List.of(
                new com.railcab.franchise.domain.commission.WalletPosting.SaleShare(CommissionParty.PLATFORM, null, new BigDecimal("80")),
                new com.railcab.franchise.domain.commission.WalletPosting.SaleShare(CommissionParty.OWNER, "owner-1", new BigDecimal("20"))),
                "INR"));

        assertThat(body).containsEntry("appCode", "MATRIMONY").containsEntry("saleEventId", "sale-1").containsEntry("refundEventId", "refund-1")
                .containsEntry("amount", new Money("INR", new BigDecimal("100.00")));
        @SuppressWarnings("unchecked")
        java.util.List<Map<String, Object>> shares = (java.util.List<Map<String, Object>>) body.get("shares");
        assertThat(shares.get(0)).containsOnlyKeys("party", "amount");
        assertThat(shares.get(1)).containsEntry("userId", "owner-1").containsEntry("amount", new Money("INR", new BigDecimal("20.00")));
    }

    @org.junit.jupiter.api.Test
    void anAgentAllocationNamesTheAgentTheMembershipAndTheAmountToThePaisa() {
        Map<String, Object> body = WalletPostingClient.allocationBody("MATRIMONY", "f-1", "m-1", "agent-1", new BigDecimal("8000"), "AED");

        org.assertj.core.api.Assertions.assertThat(body).containsExactly(java.util.Map.entry("userId", "agent-1"),
                java.util.Map.entry("appCode", "MATRIMONY"), java.util.Map.entry("franchiseId", "f-1"),
                java.util.Map.entry("memberId", "m-1"), java.util.Map.entry("amount", new Money("AED", new BigDecimal("8000.00"))));
    }
}
