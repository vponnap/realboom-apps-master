package com.railcab.train.commission.repository;

import com.railcab.train.commission.persistence.TrainClassCommission;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/** Spring Data repository behind {@link TrainClassCommissionJpaAdapter}. */
public interface TrainClassCommissionJpaRepository extends JpaRepository<TrainClassCommission, Long> {

    /** Finds by class code. */
    Optional<TrainClassCommission> findByClassCodeAndTenantId(String classCode, String tenantId);

    Optional<TrainClassCommission> findByClassCodeAndTenantIdIsNull(String classCode);

    /** Existence check on the class code. */
    boolean existsByClassCodeAndTenantId(String classCode, String tenantId);

    boolean existsByClassCodeAndTenantIdIsNull(String classCode);

    /** All rows ordered by class code. */
    List<TrainClassCommission> findAllByOrderByClassCodeAsc();
}
