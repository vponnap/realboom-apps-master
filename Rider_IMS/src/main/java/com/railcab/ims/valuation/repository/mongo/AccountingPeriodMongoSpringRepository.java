package com.railcab.ims.valuation.repository.mongo;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import com.railcab.ims.valuation.persistence.mongo.AccountingPeriodDocument;

interface AccountingPeriodMongoSpringRepository extends MongoRepository<AccountingPeriodDocument, String> {

    @Query("{ legalEntityId: ?0, periodStart: { $lte: ?1 }, periodEnd: { $gte: ?1 } }")
    List<AccountingPeriodDocument> findByLegalEntityIdAndDate(String legalEntityId, LocalDate date);
}
