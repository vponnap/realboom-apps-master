package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.sales.MatrimonySaleEnums;
import com.matrimonial.api.domain.sales.MatrimonySaleReversal;
import com.matrimonial.api.repository.MatrimonySaleReversalRepository;
import com.matrimonial.api.repository.document.MatrimonySaleReversalDocument;
import com.matrimonial.api.repository.mapper.MatrimonySaleReversalMapper;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

/** Mongo adapter of the {@link MatrimonySaleReversalRepository} port. A duplicate event id is refused by the unique index. */
@Repository
@Profile("mongo")
@RequiredArgsConstructor
public class MongoMatrimonySaleReversalRepositoryImpl implements MatrimonySaleReversalRepository {

    private final SpringDataMatrimonySaleReversalMongoRepository repository;
    private final MatrimonySaleReversalMapper mapper;
    private final MongoTemplate template;

    @Override
    public MatrimonySaleReversal save(MatrimonySaleReversal reversal) {
        return mapper.toDomain(repository.save(mapper.toDocument(reversal)));
    }

    @Override
    public Optional<MatrimonySaleReversal> findByEventId(String eventId) {
        return repository.findByEventId(eventId).map(mapper::toDomain);
    }

    @Override
    public List<MatrimonySaleReversal> findBySaleEventId(String saleEventId) {
        return repository.findBySaleEventId(saleEventId).stream().map(mapper::toDomain).toList();
    }

    @Override
    public List<MatrimonySaleReversal> findDue(Instant now, int limit) {
        Criteria due = new Criteria().andOperator(
                Criteria.where("status").is(MatrimonySaleEnums.ReversalStatus.PENDING),
                new Criteria().orOperator(Criteria.where("nextAttemptAt").is(null), Criteria.where("nextAttemptAt").lte(now)));
        Query query = new Query(due).with(Sort.by("createdAt").and(Sort.by("id"))).limit(limit);
        return template.find(query, MatrimonySaleReversalDocument.class).stream().map(mapper::toDomain).toList();
    }
}
