package com.railcab.config.qa.adapter.out.jpa;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.railcab.config.qa.domain.QaConstants;

/**
 * Creates the counter row of the studio case numbers when it is missing (a database that did not run the migration's
 * insert). It runs in a transaction of its own, so that two creators racing to create the row cannot poison the transaction
 * of the case being stored: the loser simply fails here and carries on with the row the winner made.
 */
@Component
@ConditionalOnProperty(prefix = "railcab.config.persistence", name = "type", havingValue = "postgres")
public class QaStudioCounterSeeder {

    private final QaStudioCounterJpaRepository counters;

    public QaStudioCounterSeeder(QaStudioCounterJpaRepository counters) {
        this.counters = counters;
    }

    /** Inserts the row (last number 0) unless it exists. May throw when another transaction inserted it first. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void ensureRow() {
        if (!counters.existsById(QaConstants.STUDIO_COUNTER_ID)) {
            QaStudioCounterEntity row = new QaStudioCounterEntity();
            row.setId(QaConstants.STUDIO_COUNTER_ID);
            row.setLastNumber(0);
            counters.saveAndFlush(row);
        }
    }
}
