package com.matrimonial.api.domain.franchise;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * What a broker shows a family beyond the ordinary profile: land and property, the job, the family, what is expected, the
 * horoscope, and the customer's consent to be shown. One per profile; kept apart from {@code Profile} so the existing profile
 * flows are untouched. {@code tenantId} and {@code franchiseId} are copied from the customer when the biodata is first saved.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FranchiseBiodata {
    private String id;
    private String profileId;
    private String tenantId;
    private String franchiseId;

    private BigDecimal landAcres;
    private String landDetails;
    private String propertyDetails;

    private String employer;
    private FranchiseMatrimonyEnums.JobSector jobSector;
    private String jobLocation;

    private String fatherName;
    private String fatherOccupation;
    private String motherName;
    private String motherOccupation;
    private String siblings;
    private String nativePlace;
    private String relatives;

    private String expectations;

    private String birthTime;
    private String birthPlace;
    private String horoscopeDocumentId;

    /** When the customer agreed to be listed and shown; null until consent is recorded. */
    private Instant consentAt;
    private FranchiseMatrimonyEnums.ConsentMode consentMode;
    private String consentEvidenceDocumentId;
    private String consentRecordedBy;

    private Instant createdAt;
    private Instant updatedAt;
    private Long version;

    public boolean hasConsent() {
        return consentAt != null;
    }
}
