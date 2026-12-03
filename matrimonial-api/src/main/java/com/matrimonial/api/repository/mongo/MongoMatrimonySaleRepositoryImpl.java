package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.sales.MatrimonySale;
import com.matrimonial.api.domain.sales.MatrimonySaleEnums;
import com.matrimonial.api.repository.MatrimonySaleRepository;
import com.matrimonial.api.repository.document.MatrimonySaleDocument;
import com.matrimonial.api.repository.mapper.MatrimonySaleMapper;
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

/** Mongo adapter of the {@link MatrimonySaleRepository} port. A duplicate event id is refused by the unique index. */
@Repository
@Profile("mongo")
@RequiredArgsConstructor
public class MongoMatrimonySaleRepositoryImpl implements MatrimonySaleRepository {

    private final SpringDataMatrimonySaleMongoRepository repository;
    private final MatrimonySaleMapper mapper;
    private final MongoTemplate template;

    @Override
    public MatrimonySale save(MatrimonySale sale) {
        return mapper.toDomain(repository.save(mapper.toDocument(sale)));
    }

    @Override
    public Optional<MatrimonySale> findByEventId(String eventId) {
        return repository.findByEventId(eventId).map(mapper::toDomain);
    }

    @Override
    public List<MatrimonySale> findDue(Instant now, int limit) {
        Criteria due = new Criteria().andOperator(
                Criteria.where("status").is(MatrimonySaleEnums.PostingStatus.PENDING),
                new Criteria().orOperator(Criteria.where("nextAttemptAt").is(null), Criteria.where("nextAttemptAt").lte(now)));
        Query query = new Query(due).with(Sort.by("createdAt").and(Sort.by("id"))).limit(limit);
        return template.find(query, MatrimonySaleDocument.class).stream().map(mapper::toDomain).toList();
    }
}
