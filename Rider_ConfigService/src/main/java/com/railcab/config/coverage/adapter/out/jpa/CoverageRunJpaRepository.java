package com.railcab.config.coverage.adapter.out.jpa;

import java.util.Collection;
import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Spring Data repository behind {@link CoverageRunJpaAdapter}. */
public interface CoverageRunJpaRepository extends JpaRepository<CoverageRunEntity, String> {

    /** Index columns only; ordering comes from the pageable. */
    List<CoverageRunSummaryRow> findAllBy(Pageable pageable);

    @Query("select c.runId from CoverageRunEntity c")
    List<String> findRunIds(Pageable pageable);

    @Modifying
    @Query("delete from CoverageRunEntity c where c.runId in :ids")
    int deleteByRunIds(@Param("ids") Collection<String> ids);
}
