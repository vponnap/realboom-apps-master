package com.railcab.wallet.domain.port;

import com.railcab.wallet.domain.model.ReconciliationMismatch;
import com.railcab.wallet.domain.model.ReconciliationRun;

import java.util.List;

/** Reconciliation runs and the ledger invariant checks they execute. */
public interface ReconciliationRepository {

    void insert(ReconciliationRun run);

    void update(ReconciliationRun run);

    /** @return number of ledger accounts */
    int countAccounts();

    /** @return accounts whose cached balance differs from the signed sum of their entries */
    List<ReconciliationMismatch> accountBalanceMismatches();

    /** @return journals whose debits differ from their credits, or that have fewer than two entries */
    List<ReconciliationMismatch> journalImbalances();

    /** @return a mismatch when all debits of the ledger differ from all credits */
    List<ReconciliationMismatch> globalImbalance();

    /** @return customer wallets whose lot remainders do not add up to the wallet balance */
    List<ReconciliationMismatch> lotRemainderMismatches();

    /** @return customers whose HELD allocations do not add up to their CUSTOMER_HELD balance */
    List<ReconciliationMismatch> heldAllocationMismatches();

    /** @return pending accounts whose balance differs from what the sales still PENDING parked in them */
    List<ReconciliationMismatch> pendingSettlementMismatches();
}
