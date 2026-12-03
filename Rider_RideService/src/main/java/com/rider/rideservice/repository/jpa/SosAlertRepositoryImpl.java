package com.rider.rideservice.repository.jpa;

import com.rider.rideservice.entity.SosAlertEntity;
import com.rider.rideservice.repository.SosAlertRepository;
import com.rider.rideservice.security.TenantAccess;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/** JPA/Postgres adapter for {@link SosAlertRepository}. */
@Repository
@RequiredArgsConstructor
class SosAlertRepositoryImpl implements SosAlertRepository {

    private final JpaSosAlertRepository jpaRepository;

    @Override
    public SosAlertEntity save(SosAlertEntity alert) {
        return jpaRepository.save(alert);
    }

    @Override
    public List<SosAlertEntity> findByStatusAndCreatedAtBefore(String status, LocalDateTime before) {
        return jpaRepository.findByStatusAndCreatedAtBefore(status, before);
    }

    @Override
    public Optional<SosAlertEntity> findById(String id) {
        return jpaRepository.findById(id).filter(alert -> TenantAccess.canSee(alert.getTenantId()));
    }

    @Override
    public Page<SosAlertEntity> search(String status, String userType, Pageable pageable) {
        Specification<SosAlertEntity> spec = TenantSpecifications.visible();
        if (status != null) {
            spec = spec.and(TenantSpecifications.attributeEquals("status", status));
        }
        if (userType != null) {
            spec = spec.and(TenantSpecifications.attributeEquals("userType", userType));
        }
        return jpaRepository.findAll(spec, PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                Sort.by(Sort.Direction.DESC, "createdAt")));
    }

    @Override
    public List<SosAlertEntity> findAllByOrderByCreatedAtDesc() {
        return jpaRepository.findAll(TenantSpecifications.<SosAlertEntity>visible(), Sort.by(Sort.Direction.DESC, "createdAt"));
    }
}
