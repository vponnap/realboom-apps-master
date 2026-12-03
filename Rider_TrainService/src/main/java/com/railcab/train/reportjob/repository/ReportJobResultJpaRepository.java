package com.railcab.train.reportjob.repository;

import com.railcab.train.reportjob.persistence.ReportJobResult;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data repository of the stored result files. */
public interface ReportJobResultJpaRepository extends JpaRepository<ReportJobResult, Long> {
}
