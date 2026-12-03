package com.matrimonial.api.domain.franchise;

import org.junit.jupiter.api.Test;

import java.util.EnumSet;

import static org.assertj.core.api.Assertions.assertThat;

/** The order in which a broker-led proposal may move: shown, liked, met, agreed, fixed; and the ways it can end. */
class ProposalStageTest {

    @Test
    void followsTheTraditionalOrder() {
        assertThat(ProposalStage.SHARED.next()).containsExactlyInAnyOrder(ProposalStage.A_LIKED, ProposalStage.A_DECLINED, ProposalStage.WITHDRAWN);
        assertThat(ProposalStage.A_LIKED.next()).containsExactlyInAnyOrder(ProposalStage.SHOWN_TO_B, ProposalStage.WITHDRAWN);
        assertThat(ProposalStage.SHOWN_TO_B.next()).containsExactlyInAnyOrder(ProposalStage.B_LIKED, ProposalStage.B_DECLINED, ProposalStage.WITHDRAWN);
        assertThat(ProposalStage.B_LIKED.next()).containsExactlyInAnyOrder(ProposalStage.MEETING_SET, ProposalStage.WITHDRAWN);
        assertThat(ProposalStage.MET.next()).containsExactlyInAnyOrder(ProposalStage.FAMILY_TALKS, ProposalStage.FAMILIES_DECLINED, ProposalStage.WITHDRAWN);
        assertThat(ProposalStage.FAMILY_TALKS.next()).containsExactlyInAnyOrder(ProposalStage.FAMILIES_AGREED, ProposalStage.FAMILIES_DECLINED, ProposalStage.WITHDRAWN);
        assertThat(ProposalStage.FAMILIES_AGREED.next()).containsExactlyInAnyOrder(ProposalStage.MARRIAGE_FIXED, ProposalStage.WITHDRAWN);
        assertThat(ProposalStage.MARRIAGE_FIXED.next()).containsExactlyInAnyOrder(ProposalStage.CONFIRMED, ProposalStage.WITHDRAWN);
    }

    @Test
    void aMeetingCanBeRescheduledBeforeItHappens() {
        assertThat(ProposalStage.MEETING_SET.canMoveTo(ProposalStage.MEETING_SET)).isTrue();
        assertThat(ProposalStage.MEETING_SET.canMoveTo(ProposalStage.MET)).isTrue();
    }

    @Test
    void stagesCannotBeSkippedOrGoBackwards() {
        assertThat(ProposalStage.SHARED.canMoveTo(ProposalStage.B_LIKED)).isFalse();
        assertThat(ProposalStage.A_LIKED.canMoveTo(ProposalStage.MEETING_SET)).isFalse();
        assertThat(ProposalStage.MET.canMoveTo(ProposalStage.B_LIKED)).isFalse();
        assertThat(ProposalStage.FAMILIES_AGREED.canMoveTo(ProposalStage.FAMILY_TALKS)).isFalse();
    }

    @Test
    void anEndedProposalGoesNowhere() {
        for (ProposalStage ended : EnumSet.of(ProposalStage.A_DECLINED, ProposalStage.B_DECLINED, ProposalStage.FAMILIES_DECLINED,
                ProposalStage.WITHDRAWN, ProposalStage.CONFIRMED)) {
            assertThat(ended.isTerminal()).as(ended.name()).isTrue();
            assertThat(ended.next()).as(ended.name()).isEmpty();
        }
    }

    @Test
    void aFixedMarriageIsNotTheEndUntilBothFamiliesConfirm() {
        assertThat(ProposalStage.MARRIAGE_FIXED.isTerminal()).isFalse();
        assertThat(ProposalStage.CONFIRMED.isTerminal()).isTrue();
    }

    @Test
    void everyOpenStageCanBeWithdrawn() {
        for (ProposalStage open : ProposalStage.values()) {
            if (!open.isTerminal()) {
                assertThat(open.canMoveTo(ProposalStage.WITHDRAWN)).as(open.name()).isTrue();
            }
        }
    }

    @Test
    void onlyDeclinesAndWithdrawalsEndWithoutAMarriage() {
        assertThat(ProposalStage.A_DECLINED.isDecline()).isTrue();
        assertThat(ProposalStage.FAMILIES_DECLINED.isDecline()).isTrue();
        assertThat(ProposalStage.WITHDRAWN.isDecline()).isTrue();
        assertThat(ProposalStage.MARRIAGE_FIXED.isDecline()).isFalse();
        assertThat(ProposalStage.CONFIRMED.isDecline()).isFalse();
        assertThat(ProposalStage.MET.isDecline()).isFalse();
    }
}
