package com.railcab.reports.setup.merchant.repository.jpa;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Repository;
import org.springframework.util.StringUtils;

import com.railcab.reports.setup.merchant.model.MerchantDirectoryEntry;
import com.railcab.reports.setup.merchant.persistence.jpa.MerchantDirectoryEntity;
import com.railcab.reports.setup.merchant.repository.MerchantDirectoryRepository;
import com.railcab.reports.setup.merchant.repository.MerchantDirectorySearchFilter;

@Repository
@ConditionalOnProperty(prefix = "railcab.reports.persistence", name = "type", havingValue = "jpa")
public class MerchantDirectoryJpaRepositoryAdapter implements MerchantDirectoryRepository {

    private final MerchantDirectoryJpaSpringRepository springRepository;

    public MerchantDirectoryJpaRepositoryAdapter(MerchantDirectoryJpaSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public MerchantDirectoryEntry save(MerchantDirectoryEntry entry) {
        return toDomain(springRepository.save(toEntity(entry)));
    }

    @Override
    public MerchantDirectoryEntry update(MerchantDirectoryEntry entry) {
        return toDomain(springRepository.save(toEntity(entry)));
    }

    @Override
    public List<String> findAllMids() {
        return springRepository.findAll().stream()
                .map(MerchantDirectoryEntity::getMid)
                .filter(Objects::nonNull)
                .distinct().toList();
    }

    @Override
    public List<String> findAllMidsByProductName(String productName) {
        if (!StringUtils.hasText(productName)) {
            return List.of();
        }
        return springRepository.findByProductName(productName).stream()
                .map(MerchantDirectoryEntity::getMid)
                .filter(Objects::nonNull)
                .distinct().toList();
    }

    @Override
    public Optional<MerchantDirectoryEntry> findByIdentity(String id, String productName) {
        if (StringUtils.hasText(productName)) {
            Optional<MerchantDirectoryEntity> byId = springRepository.findById(id)
                    .filter(e -> productName.equals(e.getProductName()));
            if (byId.isPresent()) {
                return byId.map(this::toDomain);
            }
            return springRepository.findByProductNameAndMerchantId(productName, id)
                    .or(() -> springRepository.findByProductNameAndMid(productName, id))
                    .map(this::toDomain);
        }
        return springRepository.findById(id)
                .or(() -> springRepository.findByMerchantId(id))
                .or(() -> springRepository.findByMid(id))
                .map(this::toDomain);
    }

    @Override
    public List<MerchantDirectoryEntry> search(MerchantDirectorySearchFilter filter, int page, int size) {
        Specification<MerchantDirectoryEntity> spec = Specification.where(equalsIfPresent("merchantId", filter.merchantId()))
                .and(equalsIfPresent("mid", filter.mid()))
                .and(equalsIfPresent("merchantName", filter.merchantName()))
                .and(equalsIfPresent("merchantStatus", filter.merchantStatus()))
                .and(equalsIfPresent("status", filter.status()))
                .and(equalsIfPresent("tenantId", filter.tenantId()))
                .and(equalsIfPresent("organizationId", filter.organizationId()))
                .and(equalsIfPresent("productName", filter.productName()));
        int safePage = Math.max(page, 0);
        int safeSize = size > 0 ? Math.min(size, 1000) : 1000;
        PageRequest pageRequest = PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.ASC, "productName", "mid"));
        return springRepository.findAll(spec, pageRequest).getContent().stream().map(this::toDomain).toList();
    }

    private Specification<MerchantDirectoryEntity> equalsIfPresent(String field, String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        return (root, query, cb) -> cb.equal(root.get(field), value);
    }

    @Override
    public Optional<MerchantDirectoryEntry> findByProductNameAndMid(String productName, String mid) {
        return springRepository.findByProductNameAndMid(productName, mid).map(this::toDomain);
    }

    @Override
    public List<MerchantDirectoryEntry> findPageByProductNameAfterMid(String productName, String cursorMid, int pageSize) {
        PageRequest pageRequest = PageRequest.of(0, pageSize);
        List<MerchantDirectoryEntity> results = StringUtils.hasText(cursorMid)
                ? springRepository.findByProductNameAndMidGreaterThanOrderByMidAsc(productName, cursorMid, pageRequest)
                : springRepository.findByProductNameOrderByMidAsc(productName, pageRequest);
        return results.stream().map(this::toDomain).toList();
    }

    private MerchantDirectoryEntry toDomain(MerchantDirectoryEntity entity) {
        MerchantDirectoryEntry entry = new MerchantDirectoryEntry();
        entry.setId(entity.getId());
        entry.setProductName(entity.getProductName());
        entry.setMerchantId(entity.getMerchantId());
        entry.setMid(entity.getMid());
        entry.setMerchantName(entity.getMerchantName());
        entry.setSubMerchantId(entity.getSubMerchantId());
        entry.setMerchantVpa(entity.getMerchantVpa());
        entry.setMccCode(entity.getMccCode());
        entry.setMerchantStatus(entity.getMerchantStatus());
        entry.setOrchestrationEnabled(entity.getOrchestrationEnabled());
        entry.setTenantId(entity.getTenantId());
        entry.setEmail(entity.getEmail());
        entry.setMobileNumber(entity.getMobileNumber());
        entry.setOrganizationId(entity.getOrganizationId());
        entry.setStatus(entity.getStatus());
        entry.setActive(entity.getActive());
        entry.setCreatedBy(entity.getCreatedBy());
        entry.setCreatedAt(entity.getCreatedAt());
        entry.setIsDeleted(entity.getIsDeleted());
        entry.setVersion(entity.getVersion());
        entry.setIsLatest(entity.getIsLatest());
        entry.setDeletedAt(entity.getDeletedAt());
        entry.setDeletedBy(entity.getDeletedBy());
        entry.setDeprecated(entity.getDeprecated());
        entry.setLastUpdateSemantic(entity.getLastUpdateSemantic());
        entry.setChangeReason(entity.getChangeReason());
        entry.setValidated(entity.getValidated());
        entry.setUpdatedBy(entity.getUpdatedBy());
        entry.setUpdatedAt(entity.getUpdatedAt());
        return entry;
    }

    private MerchantDirectoryEntity toEntity(MerchantDirectoryEntry entry) {
        return MerchantDirectoryEntity.builder()
                .id(entry.getId())
                .productName(entry.getProductName())
                .merchantId(entry.getMerchantId())
                .mid(entry.getMid())
                .merchantName(entry.getMerchantName())
                .subMerchantId(entry.getSubMerchantId())
                .merchantVpa(entry.getMerchantVpa())
                .mccCode(entry.getMccCode())
                .merchantStatus(entry.getMerchantStatus())
                .orchestrationEnabled(entry.getOrchestrationEnabled())
                .tenantId(entry.getTenantId())
                .email(entry.getEmail())
                .mobileNumber(entry.getMobileNumber())
                .organizationId(entry.getOrganizationId())
                .status(entry.getStatus())
                .active(entry.getActive())
                .createdBy(entry.getCreatedBy())
                .createdAt(entry.getCreatedAt())
                .isDeleted(entry.getIsDeleted())
                .version(entry.getVersion())
                .isLatest(entry.getIsLatest())
                .deletedAt(entry.getDeletedAt())
                .deletedBy(entry.getDeletedBy())
                .deprecated(entry.getDeprecated())
                .lastUpdateSemantic(entry.getLastUpdateSemantic())
                .changeReason(entry.getChangeReason())
                .validated(entry.getValidated())
                .updatedBy(entry.getUpdatedBy())
                .updatedAt(entry.getUpdatedAt())
                .build();
    }
}
