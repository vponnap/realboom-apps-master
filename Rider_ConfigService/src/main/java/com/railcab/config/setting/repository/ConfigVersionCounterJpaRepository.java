package com.railcab.config.setting.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import com.railcab.config.setting.persistence.ConfigVersionCounter;

/** Spring Data repository behind {@link ConfigVersionCounterJpaAdapter}. */
public interface ConfigVersionCounterJpaRepository extends JpaRepository<ConfigVersionCounter, Integer> {

    /** Increments the counter; the row stays locked until the transaction ends. Returns the rows touched. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update ConfigVersionCounter c set c.currentVersion = c.currentVersion + 1, c.updatedAt = :now where c.id = 1")
    int increment(@org.springframework.data.repository.query.Param("now") java.time.Instant now);

    @Query("select c.currentVersion from ConfigVersionCounter c where c.id = 1")
    Long currentVersion();
}
