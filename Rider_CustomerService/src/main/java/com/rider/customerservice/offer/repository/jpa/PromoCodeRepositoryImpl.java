package com.rider.customerservice.offer.repository.jpa;

import com.rider.customerservice.offer.entity.PromoCodeEntity;
import com.rider.customerservice.offer.repository.PromoCodeRepository;
import com.rider.customerservice.security.OrganizationRowChooser;
import com.rider.customerservice.security.TenantAccess;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** JPA/Postgres adapter for {@link PromoCodeRepository}. */
@Repository
@RequiredArgsConstructor
class PromoCodeRepositoryImpl implements PromoCodeRepository {

    private final JpaPromoCodeRepository jpaRepository;

    /**
     * Active promos of the caller's organization plus the shared ones; when both exist for the same code the
     * organization's own promo is listed and the shared one is left out. Order (valid-until ascending) is kept.
     */
    @Override
    public List<PromoCodeEntity> findByIsActiveTrueOrderByValidUntilAsc() {
        TenantAccess.Scope scope = TenantAccess.scope();
        Map<String, List<PromoCodeEntity>> byCode = new LinkedHashMap<>();
        for (PromoCodeEntity promo : jpaRepository.findByIsActiveTrueOrderByValidUntilAsc()) {
            if (scope.allows(promo.getTenantId())) {
                byCode.computeIfAbsent(promo.getCode(), code -> new ArrayList<>()).add(promo);
            }
        }
        return byCode.values().stream()
                .map(rows -> OrganizationRowChooser.choose(rows, PromoCodeEntity::getTenantId, scope))
                .flatMap(Optional::stream)
                .sorted(Comparator.comparing(PromoCodeEntity::getValidUntil,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
    }
}
