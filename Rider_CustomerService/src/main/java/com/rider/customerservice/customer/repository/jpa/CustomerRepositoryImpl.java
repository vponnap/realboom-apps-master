package com.rider.customerservice.customer.repository.jpa;

import com.rider.customerservice.customer.entity.AccountStatus;
import com.rider.customerservice.customer.entity.CustomerEntity;
import com.rider.customerservice.customer.repository.CustomerRepository;
import com.rider.customerservice.security.TenantAccess;
import com.rider.customerservice.security.TenantSpecifications;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Repository;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/** JPA/Postgres adapter for {@link CustomerRepository}. */
@Repository
@RequiredArgsConstructor
class CustomerRepositoryImpl implements CustomerRepository {

    /** LIKE escape char for user-supplied search text ('!' avoids backslash quirks across DBs). */
    private static final char LIKE_ESCAPE = '!';

    private final JpaCustomerRepository jpaRepository;

    @Override
    public CustomerEntity save(CustomerEntity customer) {
        return jpaRepository.save(customer);
    }

    @Override
    public Optional<CustomerEntity> findById(String customerId) {
        return jpaRepository.findById(customerId).filter(c -> TenantAccess.canSee(c.getTenantId()));
    }

    /** Deliberately not organization-scoped: a job with no caller, working through every organization's new customers. */
    @Override
    public List<CustomerEntity> findAwaitingWelcomeCredits(int limit) {
        return jpaRepository.findAwaitingWelcomeCredits(PageRequest.of(0, limit));
    }

    @Override
    public void markWelcomeCreditsGranted(String customerId, LocalDateTime grantedAt) {
        jpaRepository.markWelcomeCreditsGranted(customerId, grantedAt);
    }

    /** Deliberately not organization-scoped: ids are unique platform-wide, so a create must see another organization's row. */
    @Override
    public boolean existsById(String customerId) {
        return jpaRepository.existsById(customerId);
    }

    @Override
    public void delete(CustomerEntity customer) {
        jpaRepository.delete(customer);
    }

    @Override
    public boolean existsByPhoneNumberInOrganization(String phoneNumber, String tenantId) {
        return StringUtils.hasText(tenantId)
                ? jpaRepository.existsByPhoneNumberAndTenantId(phoneNumber, tenantId)
                : jpaRepository.existsByPhoneNumberAndTenantIdIsNull(phoneNumber);
    }

    @Override
    public Page<CustomerEntity> searchForAdmin(String search, AccountStatus status, Pageable pageable) {
        Specification<CustomerEntity> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (StringUtils.hasText(search)) {
                String pattern = "%" + escapeLike(search.trim().toLowerCase(Locale.ROOT)) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("name")), pattern, LIKE_ESCAPE),
                        cb.like(cb.lower(root.get("phoneNumber")), pattern, LIKE_ESCAPE),
                        cb.like(cb.lower(root.get("email")), pattern, LIKE_ESCAPE)));
            }
            if (status != null) {
                Predicate byStatus = cb.equal(root.get("status"), status);
                predicates.add(status == AccountStatus.ACTIVE
                        ? cb.or(byStatus, cb.isNull(root.get("status")))
                        : byStatus);
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        return jpaRepository.findAll(spec.and(TenantSpecifications.visibleToCaller()), pageable);
    }

    @Override
    public long count() {
        return jpaRepository.count(TenantSpecifications.visibleToCaller());
    }

    @Override
    public long countByStatus(AccountStatus status) {
        TenantAccess.Scope scope = TenantAccess.scope();
        return jpaRepository.countByStatusIncludingNull(status, status == AccountStatus.ACTIVE,
                scope.unrestricted(), scope.tenantId());
    }

    @Override
    public long countCreatedBefore(LocalDateTime before) {
        TenantAccess.Scope scope = TenantAccess.scope();
        return jpaRepository.countCreatedBefore(before, scope.unrestricted(), scope.tenantId());
    }

    @Override
    public Map<YearMonth, Long> countCreatedPerMonthSince(LocalDateTime from) {
        Map<YearMonth, Long> result = new HashMap<>();
        TenantAccess.Scope scope = TenantAccess.scope();
        for (Object[] row : jpaRepository.countCreatedPerMonthSince(from, scope.unrestricted(), scope.tenantId())) {
            YearMonth month = YearMonth.of(((Number) row[0]).intValue(), ((Number) row[1]).intValue());
            result.merge(month, ((Number) row[2]).longValue(), Long::sum);
        }
        return result;
    }

    private static String escapeLike(String value) {
        return value.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }
}
