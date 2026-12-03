package com.matrimonial.api.repository.document;

import com.matrimonial.api.domain.franchise.FranchiseMatrimonyEnums;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

/** Persistence form of {@link com.matrimonial.api.domain.franchise.FranchiseBiodata} (collection franchise_biodata). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "franchise_biodata")
public class FranchiseBiodataDocument {
    @Id
    private String id;

    @Indexed(unique = true)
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

    private Instant consentAt;

    private FranchiseMatrimonyEnums.ConsentMode consentMode;

    private String consentEvidenceDocumentId;

    private String consentRecordedBy;

    private Instant createdAt;

    private Instant updatedAt;

    @Version
    private Long version;
}
