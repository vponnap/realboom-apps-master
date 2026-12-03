package com.railcab.train.commission.repository;

import com.railcab.train.commission.persistence.TrainClassCommissionCurrencies;
import com.railcab.train.config.TrainMoneyProperties;
import com.railcab.train.security.TenantAccess;
import com.railcab.train.commission.persistence.TrainClassCommission;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/** JPA implementation of {@link TrainClassCommissionRepository}; active when {@code railcab.train.persistence.type=postgres}. */
@Repository
@ConditionalOnProperty(prefix = "railcab.train.persistence", name = "type", havingValue = "postgres")
public class TrainClassCommissionJpaAdapter implements TrainClassCommissionRepository {

    private final TrainClassCommissionJpaRepository jpa;
    private final TrainMoneyProperties money;

    /**
     * Creates the adapter.
     *
     * @param jpa   the Spring Data repository
     * @param money the currency for a new amount (railcab.train.currency)
     */
    public TrainClassCommissionJpaAdapter(TrainClassCommissionJpaRepository jpa, TrainMoneyProperties money) {
        this.jpa = jpa;
        this.money = money;
    }

    @Override
    public TrainClassCommission save(TrainClassCommission commission) {
        if (commission.getId() == null && commission.getTenantId() == null) {
            commission.setTenantId(TenantAccess.stamp());
        }
        TrainClassCommissionCurrencies.fill(commission, money.getCurrency());
        return jpa.save(commission);
    }

    @Override
    public Optional<TrainClassCommission> findById(Long id) {
        return jpa.findById(id).filter(c -> TenantAccess.canSee(c.getTenantId()));
    }

    @Override
    public boolean existsById(Long id) {
        return findById(id).isPresent();
    }

    @Override
    public Optional<TrainClassCommission> findExact(String classCode, String tenantId) {
        return tenantId == null ? jpa.findByClassCodeAndTenantIdIsNull(classCode) : jpa.findByClassCodeAndTenantId(classCode, tenantId);
    }

    @Override
    public boolean existsByClassCode(String classCode) {
        String tenantId = TenantAccess.stamp();
        return tenantId == null ? jpa.existsByClassCodeAndTenantIdIsNull(classCode) : jpa.existsByClassCodeAndTenantId(classCode, tenantId);
    }

    @Override
    public List<TrainClassCommission> findAllOrderByClassCode() {
        // Own rates and shared rates; where both define a class, the organization's own rate is the one it sees.
        java.util.Map<String, TrainClassCommission> byClass = new java.util.TreeMap<>();
        for (TrainClassCommission c : jpa.findAllByOrderByClassCodeAsc()) {
            if (TenantAccess.canSee(c.getTenantId())) {
                byClass.merge(c.getClassCode(), c, (a, b) -> a.getTenantId() != null ? a : b);
            }
        }
        return new java.util.ArrayList<>(byClass.values());
    }

    @Override
    public void deleteById(Long id) {
        jpa.deleteById(id);
    }
}
