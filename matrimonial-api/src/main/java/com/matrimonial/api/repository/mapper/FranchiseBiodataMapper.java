package com.matrimonial.api.repository.mapper;

import com.matrimonial.api.domain.franchise.FranchiseBiodata;
import com.matrimonial.api.repository.document.FranchiseBiodataDocument;
import org.springframework.stereotype.Component;

/** Maps {@link FranchiseBiodata} to and from its Mongo document. */
@Component
public class FranchiseBiodataMapper {

    public FranchiseBiodataDocument toDocument(FranchiseBiodata domain) {
        if (domain == null) {
            return null;
        }
        return FranchiseBiodataDocument.builder()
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

    public FranchiseBiodata toDomain(FranchiseBiodataDocument document) {
        if (document == null) {
            return null;
        }
        return FranchiseBiodata.builder()
                .id(document.getId())
                .profileId(document.getProfileId())
                .tenantId(document.getTenantId())
                .franchiseId(document.getFranchiseId())
                .landAcres(document.getLandAcres())
                .landDetails(document.getLandDetails())
                .propertyDetails(document.getPropertyDetails())
                .employer(document.getEmployer())
                .jobSector(document.getJobSector())
                .jobLocation(document.getJobLocation())
                .fatherName(document.getFatherName())
                .fatherOccupation(document.getFatherOccupation())
                .motherName(document.getMotherName())
                .motherOccupation(document.getMotherOccupation())
                .siblings(document.getSiblings())
                .nativePlace(document.getNativePlace())
                .relatives(document.getRelatives())
                .expectations(document.getExpectations())
                .birthTime(document.getBirthTime())
                .birthPlace(document.getBirthPlace())
                .horoscopeDocumentId(document.getHoroscopeDocumentId())
                .consentAt(document.getConsentAt())
                .consentMode(document.getConsentMode())
                .consentEvidenceDocumentId(document.getConsentEvidenceDocumentId())
                .consentRecordedBy(document.getConsentRecordedBy())
                .createdAt(document.getCreatedAt())
                .updatedAt(document.getUpdatedAt())
                .version(document.getVersion())
                .build();
    }
}
