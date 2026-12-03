package com.matrimonial.api.service.wallet;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** The replay and the original flow share these builders; the values are wallet history and must never change. */
class WalletIdempotencyKeysTest {

    @Test
    void keysAreExactlyTheOnesTheOriginalPathUsed() {
        assertThat(OfflineCashLedgerService.idempotencyKey("p1")).isEqualTo("MATRIMONY:OFFLINE_COLLECTION:p1");
        assertThat(WalletCreditService.referralRewardKey("r1")).isEqualTo("MATRIMONY:REFERRAL:r1");
        assertThat(WalletCreditService.activationKey("u1")).isEqualTo("MATRIMONY:ACTIVATION:u1");
    }

    @Test
    void collectionNoteMatchesTheOriginalText() {
        assertThat(OfflineCashLedgerService.collectionNote("CASH", "agent-1")).isEqualTo("CASH collected by agent-1");
    }

    @Test
    void agentFeeReferenceIsParsedBackIntoModeAndCollector() {
        var m = WalletReplayConstants.AGENT_COLLECTION_REFERENCE.matcher("BANK_TRANSFER - UTR 1 - 2 - collected by agent a-b");
        assertThat(m.matches()).isTrue();
        assertThat(m.group(1)).isEqualTo("BANK_TRANSFER");
        assertThat(m.group(2)).isEqualTo("a-b");
        assertThat(WalletReplayConstants.AGENT_COLLECTION_REFERENCE.matcher("paid to the team; confirmed by ops: x").matches()).isFalse();
    }
}
