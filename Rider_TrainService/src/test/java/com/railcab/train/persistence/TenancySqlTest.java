package com.railcab.train.persistence;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/** The organization scenarios on the SQL adapters (H2 in PostgreSQL mode). */
@PersistenceTest
class TenancySqlTest extends AbstractTenancyScenarios {

    @Autowired
    private JdbcTemplate jdbc;

    @Override
    protected void reset() {
        // Auto-committed saves outlive the test, so every table the scenarios touch is emptied explicitly.
        for (String table : new String[] {"train_bookings", "train_cancellations", "travel_users", "irctc_accounts",
                "report_job_results", "report_jobs", "train_class_commissions"}) {
            jdbc.update("delete from " + table);
        }
    }
}
