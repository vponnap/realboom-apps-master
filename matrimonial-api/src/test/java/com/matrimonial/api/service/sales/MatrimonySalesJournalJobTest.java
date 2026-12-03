package com.matrimonial.api.service.sales;

import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;

/** The scheduled run only delegates: first the due sales are posted, then the due reversals applied (a sale posted now can be reversed in the same run). */
class MatrimonySalesJournalJobTest {

    @Test
    void eachRunPostsTheDueSalesThenAppliesTheDueReversals() {
        MatrimonySalesJournalService sales = mock(MatrimonySalesJournalService.class);
        MatrimonySaleReversalService reversals = mock(MatrimonySaleReversalService.class);

        new MatrimonySalesJournalJob(sales, reversals).run();

        InOrder order = inOrder(sales, reversals);
        order.verify(sales).postDue();
        order.verify(reversals).applyDue();
    }
}
