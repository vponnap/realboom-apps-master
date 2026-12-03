package com.railcab.ims.replenishment.repository.jpa;

import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.ims.common.AuditInfo;
import com.railcab.ims.common.persistence.jpa.AuditInfoEmbeddable;
import com.railcab.ims.replenishment.ReplenishmentProposal;
import com.railcab.ims.replenishment.ReplenishmentProposalRepository;
import com.railcab.ims.replenishment.persistence.jpa.ReplenishmentProposalEntity;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mysql", matchIfMissing = true)
class ReplenishmentProposalJpaRepositoryAdapter implements ReplenishmentProposalRepository {

    private final ReplenishmentProposalJpaSpringRepository springRepository;

    ReplenishmentProposalJpaRepositoryAdapter(ReplenishmentProposalJpaSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public ReplenishmentProposal save(ReplenishmentProposal proposal) {
        return toDomain(springRepository.save(toEntity(proposal)));
    }

    @Override
    public Optional<ReplenishmentProposal> findById(String id) {
        return springRepository.findById(id).map(this::toDomain);
    }

    private ReplenishmentProposal toDomain(ReplenishmentProposalEntity entity) {
        return ReplenishmentProposal.builder()
                .id(entity.getId())
                .itemId(entity.getItemId())
                .siteId(entity.getSiteId())
                .policyId(entity.getPolicyId())
                .proposalType(entity.getProposalType())
                .sourceSiteId(entity.getSourceSiteId())
                .onHand(entity.getOnHand())
                .reserved(entity.getReserved())
                .available(entity.getAvailable())
                .safetyStock(entity.getSafetyStock())
                .reorderThreshold(entity.getReorderThreshold())
                .netRequirement(entity.getNetRequirement())
                .proposedQuantity(entity.getProposedQuantity())
                .status(entity.getStatus())
                .plannerNotes(entity.getPlannerNotes())
                .releasedTransferId(entity.getReleasedTransferId())
                .version(entity.getVersion())
                .audit(toAuditInfo(entity.getAudit()))
                .build();
    }

    private ReplenishmentProposalEntity toEntity(ReplenishmentProposal proposal) {
        return ReplenishmentProposalEntity.builder()
                .id(proposal.getId())
                .itemId(proposal.getItemId())
                .siteId(proposal.getSiteId())
                .policyId(proposal.getPolicyId())
                .proposalType(proposal.getProposalType())
                .sourceSiteId(proposal.getSourceSiteId())
                .onHand(proposal.getOnHand())
                .reserved(proposal.getReserved())
                .available(proposal.getAvailable())
                .safetyStock(proposal.getSafetyStock())
                .reorderThreshold(proposal.getReorderThreshold())
                .netRequirement(proposal.getNetRequirement())
                .proposedQuantity(proposal.getProposedQuantity())
                .status(proposal.getStatus())
                .plannerNotes(proposal.getPlannerNotes())
                .releasedTransferId(proposal.getReleasedTransferId())
                .version(proposal.getVersion())
                .audit(toAuditInfoEmbeddable(proposal.getAudit()))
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
