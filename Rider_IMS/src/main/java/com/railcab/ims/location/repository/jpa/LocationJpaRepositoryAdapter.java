package com.railcab.ims.location.repository.jpa;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.ims.common.AuditInfo;
import com.railcab.ims.common.persistence.jpa.AuditInfoEmbeddable;
import com.railcab.ims.location.Location;
import com.railcab.ims.location.LocationRepository;
import com.railcab.ims.location.persistence.jpa.LocationEntity;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mysql", matchIfMissing = true)
class LocationJpaRepositoryAdapter implements LocationRepository {

    private final LocationJpaSpringRepository springRepository;

    LocationJpaRepositoryAdapter(LocationJpaSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public Location save(Location location) {
        return toDomain(springRepository.save(toEntity(location)));
    }

    @Override
    public Optional<Location> findById(String id) {
        return springRepository.findById(id).map(this::toDomain);
    }

    @Override
    public boolean existsBySiteIdAndCodeIgnoreCase(String siteId, String code) {
        return springRepository.existsBySiteIdAndCodeIgnoreCase(siteId, code);
    }

    @Override
    public boolean existsRootByCodeIgnoreCase(String code) {
        return springRepository.existsByParentIdIsNullAndCodeIgnoreCase(code);
    }

    @Override
    public List<Location> findBySiteId(String siteId) {
        return springRepository.findBySiteId(siteId).stream().map(this::toDomain).toList();
    }

    @Override
    public List<Location> findByParentId(String parentId) {
        return springRepository.findByParentId(parentId).stream().map(this::toDomain).toList();
    }

    @Override
    public List<Location> findSiteRoots() {
        return springRepository.findByParentIdIsNull().stream().map(this::toDomain).toList();
    }

    private Location toDomain(LocationEntity entity) {
        return Location.builder()
                .id(entity.getId())
                .siteId(entity.getSiteId())
                .parentId(entity.getParentId())
                .code(entity.getCode())
                .name(entity.getName())
                .level(entity.getLevel())
                .locationType(entity.getLocationType())
                .pickSequence(entity.getPickSequence())
                .capacityWeight(entity.getCapacityWeight())
                .capacityVolume(entity.getCapacityVolume())
                .mixingRule(entity.getMixingRule())
                .temperatureBand(entity.getTemperatureBand())
                .hazmatAllowed(entity.getHazmatAllowed() == null ? new HashSet<>() : new HashSet<>(entity.getHazmatAllowed()))
                .pickable(entity.isPickable())
                .countable(entity.isCountable())
                .status(entity.getStatus())
                .owningEntityId(entity.getOwningEntityId())
                .timezone(entity.getTimezone())
                .version(entity.getVersion())
                .audit(toAuditInfo(entity.getAudit()))
                .build();
    }

    private LocationEntity toEntity(Location location) {
        return LocationEntity.builder()
                .id(location.getId())
                .siteId(location.getSiteId())
                .parentId(location.getParentId())
                .code(location.getCode())
                .name(location.getName())
                .level(location.getLevel())
                .locationType(location.getLocationType())
                .pickSequence(location.getPickSequence())
                .capacityWeight(location.getCapacityWeight())
                .capacityVolume(location.getCapacityVolume())
                .mixingRule(location.getMixingRule())
                .temperatureBand(location.getTemperatureBand())
                .hazmatAllowed(location.getHazmatAllowed() == null ? new HashSet<>() : new HashSet<>(location.getHazmatAllowed()))
                .pickable(location.isPickable())
                .countable(location.isCountable())
                .status(location.getStatus())
                .owningEntityId(location.getOwningEntityId())
                .timezone(location.getTimezone())
                .version(location.getVersion())
                .audit(toAuditInfoEmbeddable(location.getAudit()))
                .build();
    }

    private AuditInfo toAuditInfo(AuditInfoEmbeddable audit) {
        if (audit == null) {
            return null;
        }
        return AuditInfo.builder()
                .createdBy(audit.getCreatedBy())
                .createdAt(audit.getCreatedAt())
                .updatedBy(audit.getUpdatedBy())
                .updatedAt(audit.getUpdatedAt())
                .build();
    }

    private AuditInfoEmbeddable toAuditInfoEmbeddable(AuditInfo audit) {
        if (audit == null) {
            return null;
        }
        return AuditInfoEmbeddable.builder()
                .createdBy(audit.getCreatedBy())
                .createdAt(audit.getCreatedAt())
                .updatedBy(audit.getUpdatedBy())
                .updatedAt(audit.getUpdatedAt())
                .build();
    }
}
