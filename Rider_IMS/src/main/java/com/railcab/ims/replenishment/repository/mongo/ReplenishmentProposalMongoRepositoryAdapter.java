package com.railcab.ims.replenishment.repository.mongo;

import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.ims.common.AuditInfo;
import com.railcab.ims.common.persistence.mongo.AuditInfoDocument;
import com.railcab.ims.replenishment.ReplenishmentProposal;
import com.railcab.ims.replenishment.ReplenishmentProposalRepository;
import com.railcab.ims.replenishment.persistence.mongo.ReplenishmentProposalDocument;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mongo")
class ReplenishmentProposalMongoRepositoryAdapter implements ReplenishmentProposalRepository {

    private final ReplenishmentProposalMongoSpringRepository springRepository;

    ReplenishmentProposalMongoRepositoryAdapter(ReplenishmentProposalMongoSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public ReplenishmentProposal save(ReplenishmentProposal proposal) {
        return toDomain(springRepository.save(toDocument(proposal)));
    }

    @Override
    public Optional<ReplenishmentProposal> findById(String id) {
        return springRepository.findById(id).map(this::toDomain);
    }

    private ReplenishmentProposal toDomain(ReplenishmentProposalDocument doc) {
        return ReplenishmentProposal.builder()
                .id(doc.getId())
                .itemId(doc.getItemId())
                .siteId(doc.getSiteId())
                .policyId(doc.getPolicyId())
                .proposalType(doc.getProposalType())
                .sourceSiteId(doc.getSourceSiteId())
                .onHand(doc.getOnHand())
                .reserved(doc.getReserved())
                .available(doc.getAvailable())
                .safetyStock(doc.getSafetyStock())
                .reorderThreshold(doc.getReorderThreshold())
                .netRequirement(doc.getNetRequirement())
                .proposedQuantity(doc.getProposedQuantity())
                .status(doc.getStatus())
                .plannerNotes(doc.getPlannerNotes())
                .releasedTransferId(doc.getReleasedTransferId())
                .version(doc.getVersion())
                .audit(toAuditInfo(doc.getAudit()))
                .build();
    }

    private ReplenishmentProposalDocument toDocument(ReplenishmentProposal proposal) {
        return ReplenishmentProposalDocument.builder()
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
                .audit(toAuditInfoDocument(proposal.getAudit()))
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
