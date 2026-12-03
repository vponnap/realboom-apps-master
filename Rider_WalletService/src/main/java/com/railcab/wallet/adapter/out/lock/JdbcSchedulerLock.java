package com.railcab.wallet.adapter.out.lock;

import com.railcab.wallet.domain.port.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.UUID;

/**
 * PostgreSQL implementation of {@link SchedulerLock} (same as Rider_AuditService): a lease row taken with one atomic
 * {@code INSERT ... ON CONFLICT DO UPDATE ... WHERE}, so two instances can never both win. A lease of a dead holder
 * simply runs out.
 */
@Component
public class JdbcSchedulerLock implements SchedulerLock {

    private static final Logger log = LoggerFactory.getLogger(JdbcSchedulerLock.class);

    private final JdbcTemplate jdbc;
    private final String holder;

    /** @param jdbc access to the service database; the holder id is unique per process */
    @Autowired
    public JdbcSchedulerLock(JdbcTemplate jdbc) {
        this(jdbc, hostName() + "-" + UUID.randomUUID().toString().substring(0, 8));
    }

    /** Test seam: fixes the holder id. */
    JdbcSchedulerLock(JdbcTemplate jdbc, String holder) {
        this.jdbc = jdbc;
        this.holder = holder;
    }

    @Override
    public boolean tryAcquire(String name, long ttlMillis) {
        if (ttlMillis <= 0) {
            throw new IllegalArgumentException("ttlMillis must be positive");
        }
        try {
            return jdbc.update(SchedulerLockConstants.ACQUIRE_SQL, name, holder, ttlMillis) == 1;
        } catch (RuntimeException e) {
            log.warn("scheduler.lock.acquire-failed name={} reason={}", name, e.getClass().getSimpleName());
            return false;
        }
    }

    @Override
    public void release(String name) {
        try {
            jdbc.update(SchedulerLockConstants.RELEASE_SQL, name, holder);
        } catch (RuntimeException e) {
            log.warn("scheduler.lock.release-failed name={} reason={}", name, e.getClass().getSimpleName());
        }
    }

    private static String hostName() {
        try {
            return InetAddress.getLocalHost().getHostName();
        } catch (UnknownHostException e) {
            return SchedulerLockConstants.FALLBACK_HOST;
        }
    }
}
