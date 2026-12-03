package com.rider.workflowservice.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.net.InetAddress;
import java.sql.Timestamp;
import java.util.UUID;

/**
 * A lease in the database, so a periodic job runs on ONE instance at a time when the service is scaled out. An instance
 * takes the named lease for a while; the others find it taken and skip that round. If the holder dies the lease simply
 * runs out and another instance takes over, so nothing needs cleaning up. The check-and-take is one UPDATE, which the
 * database makes atomic, so two instances can never both win.
 */
@Slf4j
@Component
public class SchedulerLock {

    private final JdbcTemplate jdbc;
    private final String owner;

    public SchedulerLock(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
        this.owner = hostName() + "-" + UUID.randomUUID().toString().substring(0, 8);
    }

    /**
     * Tries to take the lease {@code name} for {@code leaseMillis}. True when this instance now holds it (and should run
     * the job); false when another instance holds it. A database problem counts as "not taken", so a job never runs
     * unprotected.
     */
    public boolean tryAcquire(String name, long leaseMillis) {
        try {
            long now = System.currentTimeMillis();
            Timestamp until = new Timestamp(now + leaseMillis);
            Timestamp nowTs = new Timestamp(now);
            int taken = jdbc.update("UPDATE workflow_locks SET locked_until = ?, locked_by = ? WHERE name = ? AND locked_until < ?",
                    until, owner, name, nowTs);
            if (taken == 1) {
                return true;
            }
            // No row yet (the first time ever): create it already held by this instance. Losing the race to create it
            // means another instance got there first.
            try {
                return jdbc.update("INSERT INTO workflow_locks (name, locked_until, locked_by) VALUES (?, ?, ?)", name, until, owner) == 1;
            } catch (DuplicateKeyException alreadyThere) {
                return false;
            }
        } catch (Exception e) {
            log.warn("workflow.lock.failed name={} reason={}", name, e.getMessage());
            return false;
        }
    }

    /** Gives the lease back early (the job finished), so the next round, here or on another instance, is not held up. */
    public void release(String name) {
        try {
            jdbc.update("UPDATE workflow_locks SET locked_until = ? WHERE name = ? AND locked_by = ?",
                    new Timestamp(0), name, owner);
        } catch (Exception e) {
            log.warn("workflow.lock.release-failed name={} reason={}", name, e.getMessage());
        }
    }

    private static String hostName() {
        try {
            return InetAddress.getLocalHost().getHostName();
        } catch (Exception e) {
            return "instance";
        }
    }
}
