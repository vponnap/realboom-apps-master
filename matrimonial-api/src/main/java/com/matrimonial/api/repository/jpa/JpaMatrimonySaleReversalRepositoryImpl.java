package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.sales.MatrimonySaleEnums;
import com.matrimonial.api.domain.sales.MatrimonySaleReversal;
import com.matrimonial.api.repository.MatrimonySaleReversalRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;

/** JPA adapter of the {@link MatrimonySaleReversalRepository} port (MySQL and PostgreSQL). A duplicate event id is refused by its unique key. */
@Repository
@Profile({"mysql", "postgresql"})
@RequiredArgsConstructor
public class JpaMatrimonySaleReversalRepositoryImpl implements MatrimonySaleReversalRepository {

    private final SpringDataMatrimonySaleReversalJpaRepository repository;
    private final MatrimonySaleReversalEntityMapper mapper;

    @Override
    public MatrimonySaleReversal save(MatrimonySaleReversal reversal) {
        return mapper.toDomain(repository.saveAndFlush(mapper.toEntity(reversal)));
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
        return repository.findDue(MatrimonySaleEnums.ReversalStatus.PENDING, now,
                        PageRequest.of(0, limit, Sort.by("createdAt").and(Sort.by("id"))))
                .stream().map(mapper::toDomain).toList();
    }
}
