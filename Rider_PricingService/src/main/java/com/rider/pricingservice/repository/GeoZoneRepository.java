package com.rider.pricingservice.repository;

import com.rider.pricingservice.domain.GeoZoneEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface GeoZoneRepository extends JpaRepository<GeoZoneEntity, String> {

    List<GeoZoneEntity> findAllByOrderByCreatedAtDesc();

    /**
     * Active zones that apply to an organization: its own plus the shared ones (no organization). A null
     * {@code tenantId} returns only the shared zones. Never another organization's.
     */
    @Query("select z from GeoZoneEntity z where z.active = true and (z.tenantId is null or z.tenantId = :tenantId)"
            + " order by z.priority desc, z.id asc")
    List<GeoZoneEntity> findActiveForTenant(@Param("tenantId") String tenantId);
}
