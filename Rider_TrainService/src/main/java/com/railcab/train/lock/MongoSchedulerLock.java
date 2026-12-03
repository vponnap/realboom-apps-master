package com.railcab.train.lock;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Component;

import java.net.InetAddress;
import java.util.Date;
import java.util.UUID;

/**
 * MongoDB implementation of {@link SchedulerLock}. A lease document per lock name in the
 * {@code scheduler_locks} collection ({@code _id} = name, fields {@code holder} and {@code lockedUntil}).
 * Take-or-renew is ONE atomic {@code findAndModify} with upsert that matches the document only when the
 * lease has run out or is already ours. When another instance holds a live lease the filter matches
 * nothing, the upsert tries to insert the same {@code _id} and fails with a duplicate-key error, which
 * means "not acquired". Expiry is judged on the clock of the instance asking, so keep instance clocks in sync.
 */
@Component
@ConditionalOnProperty(prefix = "railcab.train.persistence", name = "type", havingValue = "mongo", matchIfMissing = true)
public class MongoSchedulerLock implements SchedulerLock {

    private static final Logger log = LoggerFactory.getLogger(MongoSchedulerLock.class);

    /** Collection holding the leases. */
    public static final String COLLECTION = "scheduler_locks";

    private final MongoTemplate mongo;
    private final String holder;

    /**
     * Creates the lock for this process; the holder id is unique per process.
     *
     * @param mongo the Mongo access to the service database
     */
    @Autowired
    public MongoSchedulerLock(MongoTemplate mongo) {
        this(mongo, hostName() + "-" + UUID.randomUUID().toString().substring(0, 8));
    }

    /** Test seam: fixes the holder id. */
    MongoSchedulerLock(MongoTemplate mongo, String holder) {
        this.mongo = mongo;
        this.holder = holder;
    }

    /**
     * Tries to take (or renew) the lease {@code name} for {@code ttlMillis}.
     *
     * @param name      lease name, e.g. {@code train-reconciliation}
     * @param ttlMillis how long the lease lasts if it is not released first; must be positive
     * @return true when this instance now holds the lease and should run the job; false when another
     *         instance holds it. A database problem counts as "not taken", so a job never runs unprotected.
     */
    @Override
    public boolean tryAcquire(String name, long ttlMillis) {
        if (ttlMillis <= 0) {
            throw new IllegalArgumentException("ttlMillis must be positive");
        }
        try {
            long now = System.currentTimeMillis();
            Query query = new Query(Criteria.where("_id").is(name).orOperator(
                    Criteria.where("lockedUntil").lt(new Date(now)),
                    Criteria.where("holder").is(holder)));
            Update update = new Update().set("holder", holder).set("lockedUntil", new Date(now + ttlMillis));
            Lease lease = mongo.findAndModify(query, update,
                    FindAndModifyOptions.options().upsert(true).returnNew(true), Lease.class, COLLECTION);
            return lease != null && holder.equals(lease.holder);
        } catch (DuplicateKeyException e) {
            return false;
        } catch (RuntimeException e) {
            log.warn("scheduler.lock.acquire-failed name={} reason={}", name, e.getClass().getSimpleName());
            return false;
        }
    }

    /**
     * Gives the lease back early; only the current holder can release, a lease held by someone else is left alone.
     *
     * @param name lease name
     */
    @Override
    public void release(String name) {
        try {
            Query query = new Query(Criteria.where("_id").is(name).and("holder").is(holder));
            mongo.updateFirst(query, new Update().set("lockedUntil", new Date(System.currentTimeMillis() - 1000)),
                    COLLECTION);
        } catch (RuntimeException e) {
            log.warn("scheduler.lock.release-failed name={} reason={}", name, e.getClass().getSimpleName());
        }
    }

    private static String hostName() {
        try {
            return InetAddress.getLocalHost().getHostName();
        } catch (Exception e) {
            return "instance";
        }
    }

    /** Lease document. */
    private static final class Lease {
        @org.springframework.data.annotation.Id
        String id;
        String holder;
        Date lockedUntil;
    }
}
