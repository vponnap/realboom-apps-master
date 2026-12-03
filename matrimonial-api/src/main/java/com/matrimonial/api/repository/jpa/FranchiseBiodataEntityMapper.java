package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.franchise.FranchiseBiodata;
import org.springframework.stereotype.Component;

/** Maps {@link FranchiseBiodata} to and from its JPA entity. */
@Component
class FranchiseBiodataEntityMapper {

    FranchiseBiodataEntity toEntity(FranchiseBiodata domain) {
        if (domain == null) {
            return null;
        }
        return FranchiseBiodataEntity.builder()
                .id(domain.getId())
                .profileId(domain.getProfileId())
                .tenantId(domain.getTenantId())
                .franchiseId(domain.getFranchiseId())
                .landAcres(domain.getLandAcres())
                .landDetails(domain.getLandDetails())
                .propertyDetails(domain.getPropertyDetails())
                .employer(domain.getEmployer())
                .jobSector(domain.getJobSector())
                .jobLocation(domain.getJobLocation())
                .fatherName(domain.getFatherName())
                .fatherOccupation(domain.getFatherOccupation())
                .motherName(domain.getMotherName())
                .motherOccupation(domain.getMotherOccupation())
                .siblings(domain.getSiblings())
                .nativePlace(domain.getNativePlace())
                .relatives(domain.getRelatives())
                .expectations(domain.getExpectations())
                .birthTime(domain.getBirthTime())
                .birthPlace(domain.getBirthPlace())
                .horoscopeDocumentId(domain.getHoroscopeDocumentId())
                .consentAt(domain.getConsentAt())
                .consentMode(domain.getConsentMode())
                .consentEvidenceDocumentId(domain.getConsentEvidenceDocumentId())
                .consentRecordedBy(domain.getConsentRecordedBy())
                .createdAt(domain.getCreatedAt())
                .updatedAt(domain.getUpdatedAt())
                .version(domain.getVersion())
                .build();
    }

    FranchiseBiodata toDomain(FranchiseBiodataEntity entity) {
        if (entity == null) {
            return null;
        }
        return FranchiseBiodata.builder()
                .id(entity.getId())
                .profileId(entity.getProfileId())
                .tenantId(entity.getTenantId())
                .franchiseId(entity.getFranchiseId())
                .landAcres(entity.getLandAcres())
                .landDetails(entity.getLandDetails())
                .propertyDetails(entity.getPropertyDetails())
                .employer(entity.getEmployer())
                .jobSector(entity.getJobSector())
                .jobLocation(entity.getJobLocation())
                .fatherName(entity.getFatherName())
                .fatherOccupation(entity.getFatherOccupation())
                .motherName(entity.getMotherName())
                .motherOccupation(entity.getMotherOccupation())
                .siblings(entity.getSiblings())
                .nativePlace(entity.getNativePlace())
                .relatives(entity.getRelatives())
                .expectations(entity.getExpectations())
                .birthTime(entity.getBirthTime())
                .birthPlace(entity.getBirthPlace())
                .horoscopeDocumentId(entity.getHoroscopeDocumentId())
                .consentAt(entity.getConsentAt())
                .consentMode(entity.getConsentMode())
                .consentEvidenceDocumentId(entity.getConsentEvidenceDocumentId())
                .consentRecordedBy(entity.getConsentRecordedBy())
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .version(entity.getVersion())
                .build();
    }
}
