package com.rider.workflowservice.allocation;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Remembers who a step was last handed to, per process step, so round-robin carries on from the right person after a
 * restart and across several instances of the service. Reading takes a row lock that is held until the surrounding
 * transaction (the engine's, which is creating the task) commits, so two tasks opening at the same moment are handed to
 * different people instead of the same one.
 */
@Repository
public class AllocationCursorRepository {

    private static final String SELECT_FOR_UPDATE =
            "SELECT last_user_id FROM workflow_allocation_cursor WHERE cursor_key = ? FOR UPDATE";

    private final JdbcTemplate jdbc;

    public AllocationCursorRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Locks the step's row (creating it the first time) and returns the last person it was handed to, or null. */
    public String lockAndReadLast(String cursorKey) {
        List<String> rows = jdbc.query(SELECT_FOR_UPDATE, (rs, i) -> rs.getString(1), cursorKey);
        if (rows.isEmpty()) {
            try {
                jdbc.update("INSERT INTO workflow_allocation_cursor (cursor_key) VALUES (?)", cursorKey);
            } catch (DuplicateKeyException createdByAnotherInstance) {
                // Fine: it exists now, and the read below takes the lock on it.
            }
            rows = jdbc.query(SELECT_FOR_UPDATE, (rs, i) -> rs.getString(1), cursorKey);
        }
        return rows.isEmpty() ? null : rows.get(0);
    }

    /** Records who the step was just handed to; call after {@link #lockAndReadLast} in the same transaction. */
    public void saveLast(String cursorKey, String userId) {
        jdbc.update("UPDATE workflow_allocation_cursor SET last_user_id = ?, updated_at = CURRENT_TIMESTAMP WHERE cursor_key = ?",
                userId, cursorKey);
    }
}
