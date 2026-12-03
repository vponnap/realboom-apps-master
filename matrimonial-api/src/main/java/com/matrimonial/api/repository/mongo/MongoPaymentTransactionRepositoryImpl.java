package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.PaymentTransaction;
import com.matrimonial.api.domain.PaymentTransactionSearchCriteria;
import com.matrimonial.api.repository.PaymentTransactionRepository;
import com.matrimonial.api.repository.document.PaymentTransactionDocument;
import com.matrimonial.api.repository.mapper.PaymentTransactionMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.ArrayList;import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
@Profile("mongo")
@RequiredArgsConstructor
public class MongoPaymentTransactionRepositoryImpl implements PaymentTransactionRepository {

    private final SpringDataPaymentTransactionMongoRepository springDataPaymentTransactionMongoRepository;
    private final PaymentTransactionMapper paymentTransactionMapper;
    private final MongoTemplate mongoTemplate;

    @Override
    public PaymentTransaction save(PaymentTransaction transaction) {
        var saved = springDataPaymentTransactionMongoRepository.save(paymentTransactionMapper.toDocument(transaction));
        return paymentTransactionMapper.toDomain(saved);
    }

    @Override
    public Optional<PaymentTransaction> findById(String id) {
        return springDataPaymentTransactionMongoRepository.findById(id).map(paymentTransactionMapper::toDomain);
    }

    @Override
    public List<PaymentTransaction> findByProfileIdOrderByCreatedAtDesc(String profileId) {
        return springDataPaymentTransactionMongoRepository.findByProfileIdOrderByCreatedAtDesc(profileId).stream()
                .map(paymentTransactionMapper::toDomain)
                .toList();
    }

    @Override
    public Page<PaymentTransaction> search(PaymentTransactionSearchCriteria criteria, Pageable pageable) {
        Query query = new Query(buildCriteria(criteria)).with(Sort.by(Sort.Direction.DESC, "createdAt"));
        long total = mongoTemplate.count(query, PaymentTransactionDocument.class);
        List<PaymentTransaction> content = mongoTemplate.find(query.with(pageable), PaymentTransactionDocument.class).stream()
                .map(paymentTransactionMapper::toDomain)
                .toList();
        return new PageImpl<>(content, pageable, total);
    }

    @Override
    public long countByStatus(DomainEnums.PaymentStatus status) {
        return springDataPaymentTransactionMongoRepository.countByStatus(status);
    }

    @Override
    public BigDecimal sumAmountByStatus(DomainEnums.PaymentStatus status) {
        // Summed in the application rather than with an aggregation pipeline: amounts are
        // BigDecimal, which Mongo stores as Decimal128, and $sum over it round-trips through
        // a double. Money must not lose precision for the sake of one pipeline.
        return springDataPaymentTransactionMongoRepository.findByStatus(status).stream()
                .map(PaymentTransactionDocument::getAmount)
                .filter(java.util.Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private Criteria buildCriteria(PaymentTransactionSearchCriteria criteria) {
        List<Criteria> clauses = new ArrayList<>();
        if (criteria.profileId() != null) {
            clauses.add(Criteria.where("profileId").is(criteria.profileId()));
        }
        if (criteria.status() != null) {
            clauses.add(Criteria.where("status").is(criteria.status()));
        }
        if (criteria.type() != null) {
            clauses.add(Criteria.where("type").is(criteria.type()));
        }
        if (criteria.gatewayType() != null) {
            clauses.add(Criteria.where("gatewayType").is(criteria.gatewayType()));
        }
        if (criteria.createdFrom() != null) {
            clauses.add(Criteria.where("createdAt").gte(criteria.createdFrom()));
        }
        if (criteria.createdTo() != null) {
            clauses.add(Criteria.where("createdAt").lt(criteria.createdTo()));
        }
        return clauses.isEmpty() ? new Criteria() : new Criteria().andOperator(clauses.toArray(Criteria[]::new));
    }

    @Override
    public List<PaymentTransaction> findCreatedBetween(Instant from, Instant to) {
        return springDataPaymentTransactionMongoRepository.findCreatedBetween(from, to).stream()
                .map(paymentTransactionMapper::toDomain)
                .toList();
    }
}
