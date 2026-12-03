package com.matrimonial.api.dto.franchise;

import com.matrimonial.api.domain.franchise.FranchiseMatrimonyEnums.ConsentMode;
import com.matrimonial.api.domain.franchise.FranchiseMatrimonyEnums.JobSector;

import java.math.BigDecimal;
import java.time.Instant;

/** A customer's franchise biodata with whether consent to be shown has been recorded. */
public record FranchiseBiodataResponse(
        String profileId,
        String franchiseId,
        BigDecimal landAcres,
        String landDetails,
        String propertyDetails,
        String employer,
        JobSector jobSector,
        String jobLocation,
        String fatherName,
        String fatherOccupation,
        String motherName,
        String motherOccupation,
        String siblings,
        String nativePlace,
        String relatives,
        String expectations,
        String birthTime,
        String birthPlace,
        String horoscopeDocumentId,
        boolean consentGiven,
        Instant consentAt,
        ConsentMode consentMode,
        String consentEvidenceDocumentId,
        Instant updatedAt) {
}
