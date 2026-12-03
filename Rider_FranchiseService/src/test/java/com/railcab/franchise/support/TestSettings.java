package com.railcab.franchise.support;

import java.math.RoundingMode;

import com.railcab.franchise.domain.CoreSettings;
import com.railcab.franchise.domain.commission.CommissionParty;

/** Settings the tests run with; the 18% GST default exists only here, as the production default does only in the properties record. */
public final class TestSettings {

    private TestSettings() {
    }

    public static CoreSettings core() {
        return new CoreSettings("A_DAILY_POOL", CommissionParty.PLATFORM, false, 0, "BLOCK_GO_ONLINE", 20, 1800, RoundingMode.HALF_UP, 1000, 2000, false);
    }

    public static CoreSettings coreWithDisbursement() {
        return new CoreSettings("A_DAILY_POOL", CommissionParty.PLATFORM, false, 0, "BLOCK_GO_ONLINE", 20, 1800, RoundingMode.HALF_UP, 1000, 2000, true);
    }
}
