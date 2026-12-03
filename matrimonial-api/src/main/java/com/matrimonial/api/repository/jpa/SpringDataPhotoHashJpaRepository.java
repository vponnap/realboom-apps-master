package com.matrimonial.api.repository.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

interface SpringDataPhotoHashJpaRepository extends JpaRepository<PhotoHashEntity, String> {
    List<PhotoHashEntity> findByTenantIdAndBand0(String tenantId, int band0, org.springframework.data.domain.Pageable pageable);

    List<PhotoHashEntity> findByTenantIdAndBand1(String tenantId, int band1, org.springframework.data.domain.Pageable pageable);

    List<PhotoHashEntity> findByTenantIdAndBand2(String tenantId, int band2, org.springframework.data.domain.Pageable pageable);

    List<PhotoHashEntity> findByTenantIdAndBand3(String tenantId, int band3, org.springframework.data.domain.Pageable pageable);

}
