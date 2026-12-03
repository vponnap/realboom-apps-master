package com.railcab.ims.location.repository.mongo;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.ims.common.AuditInfo;
import com.railcab.ims.common.persistence.mongo.AuditInfoDocument;
import com.railcab.ims.location.Location;
import com.railcab.ims.location.LocationRepository;
import com.railcab.ims.location.persistence.mongo.LocationDocument;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mongo")
class LocationMongoRepositoryAdapter implements LocationRepository {

    private final LocationMongoSpringRepository springRepository;

    LocationMongoRepositoryAdapter(LocationMongoSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public Location save(Location location) {
        return toDomain(springRepository.save(toDocument(location)));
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

    private Location toDomain(LocationDocument doc) {
        return Location.builder()
                .id(doc.getId())
                .siteId(doc.getSiteId())
                .parentId(doc.getParentId())
                .code(doc.getCode())
                .name(doc.getName())
                .level(doc.getLevel())
                .locationType(doc.getLocationType())
                .pickSequence(doc.getPickSequence())
                .capacityWeight(doc.getCapacityWeight())
                .capacityVolume(doc.getCapacityVolume())
                .mixingRule(doc.getMixingRule())
                .temperatureBand(doc.getTemperatureBand())
                .hazmatAllowed(doc.getHazmatAllowed() == null ? new HashSet<>() : new HashSet<>(doc.getHazmatAllowed()))
                .pickable(doc.isPickable())
                .countable(doc.isCountable())
                .status(doc.getStatus())
                .owningEntityId(doc.getOwningEntityId())
                .timezone(doc.getTimezone())
                .version(doc.getVersion())
                .audit(toAuditInfo(doc.getAudit()))
                .build();
    }

    private LocationDocument toDocument(Location location) {
        return LocationDocument.builder()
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
                .audit(toAuditInfoDocument(location.getAudit()))
                .build();
    }

    private AuditInfo toAuditInfo(AuditInfoDocument audit) {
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

    private AuditInfoDocument toAuditInfoDocument(AuditInfo audit) {
        if (audit == null) {
            return null;
        }
        return AuditInfoDocument.builder()
                .createdBy(audit.getCreatedBy())
                .createdAt(audit.getCreatedAt())
                .updatedBy(audit.getUpdatedBy())
                .updatedAt(audit.getUpdatedAt())
                .build();
    }
}
