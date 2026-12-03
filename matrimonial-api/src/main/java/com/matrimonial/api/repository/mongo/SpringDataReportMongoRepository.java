package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.repository.document.ReportDocument;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import java.time.Instant;
import java.util.List;

interface SpringDataReportMongoRepository extends MongoRepository<ReportDocument, String> {
    List<ReportDocument> findByStatus(DomainEnums.ReportStatus status);
    Page<ReportDocument> findByStatus(DomainEnums.ReportStatus status, Pageable pageable);
    List<ReportDocument> findByReporterProfileId(String reporterProfileId);

    /**
     * Raw filter rather than a derived name: Spring Data Mongo builds one Criteria per
     * property, so a derived "createdAt >= from AND createdAt < to" throws
     * InvalidMongoDbApiUsageException at query time. `Between` would build, but it is
     * inclusive at both ends and would double-count a row sitting exactly on a bucket edge.
     */
    @Query("{ 'createdAt': { $gte: ?0, $lt: ?1 } }")
    List<ReportDocument> findCreatedBetween(Instant from, Instant to);
}
