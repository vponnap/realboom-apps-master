package com.railcab.ims.location.repository.jpa;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.railcab.ims.location.persistence.jpa.LocationEntity;

interface LocationJpaSpringRepository extends JpaRepository<LocationEntity, String> {
    boolean existsBySiteIdAndCodeIgnoreCase(String siteId, String code);

    boolean existsByParentIdIsNullAndCodeIgnoreCase(String code);

    List<LocationEntity> findBySiteId(String siteId);

    List<LocationEntity> findByParentId(String parentId);

    List<LocationEntity> findByParentIdIsNull();
}
