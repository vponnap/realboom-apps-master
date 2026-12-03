package com.railcab.config.qa.adapter.out.jpa;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data repository behind {@link QaTestSetJpaAdapter}. */
public interface QaTestSetJpaRepository extends JpaRepository<QaTestSetEntity, String> {

    Optional<QaTestSetEntity> findByName(String name);

    /** The page carries the ordering and the row limit. */
    List<QaTestSetEntity> findAllBy(Pageable pageable);
}
