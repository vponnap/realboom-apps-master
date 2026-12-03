package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.sales.MatrimonySale;
import com.matrimonial.api.domain.sales.MatrimonySaleEnums;
import com.matrimonial.api.repository.MatrimonySaleRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;

/** JPA adapter of the {@link MatrimonySaleRepository} port (MySQL and PostgreSQL). A duplicate event id is refused by its unique key. */
@Repository
@Profile({"mysql", "postgresql"})
@RequiredArgsConstructor
public class JpaMatrimonySaleRepositoryImpl implements MatrimonySaleRepository {

    private final SpringDataMatrimonySaleJpaRepository repository;
    private final MatrimonySaleEntityMapper mapper;

    @Override
    public MatrimonySale save(MatrimonySale sale) {
        return mapper.toDomain(repository.saveAndFlush(mapper.toEntity(sale)));
    }

    @Override
    public Optional<MatrimonySale> findByEventId(String eventId) {
        return repository.findByEventId(eventId).map(mapper::toDomain);
    }

    @Override
    public List<MatrimonySale> findDue(Instant now, int limit) {
        return repository.findDue(MatrimonySaleEnums.PostingStatus.PENDING, now,
                        PageRequest.of(0, limit, Sort.by("createdAt").and(Sort.by("id"))))
                .stream().map(mapper::toDomain).toList();
    }
}
