package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.franchise.FranchiseMatrimonyEnums;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Persistence form of {@link com.matrimonial.api.domain.franchise.FranchiseBiodata} (table franchise_biodata). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "franchise_biodata")
public class FranchiseBiodataEntity {
    @Id
    private String id;

    @Column(length = 255, nullable = false, unique = true)
    private String profileId;

    @Column(length = 64, nullable = false)
    private String tenantId;

    @Column(length = 64)
    private String franchiseId;

    @Column(precision = 12, scale = 2)
    private BigDecimal landAcres;

    @Column(length = 500)
    private String landDetails;

    @Column(length = 500)
    private String propertyDetails;

    @Column(length = 200)
    private String employer;

    @Enumerated(EnumType.STRING)
    @Column()
    private FranchiseMatrimonyEnums.JobSector jobSector;

    @Column(length = 200)
    private String jobLocation;

    @Column(length = 200)
    private String fatherName;

    @Column(length = 200)
    private String fatherOccupation;

    @Column(length = 200)
    private String motherName;

    @Column(length = 200)
    private String motherOccupation;

    @Column(length = 500)
    private String siblings;

    @Column(length = 200)
    private String nativePlace;

    @Column(length = 500)
    private String relatives;

    @Column(length = 1000)
    private String expectations;

    @Column(length = 20)
    private String birthTime;

    @Column(length = 200)
    private String birthPlace;

    @Column(length = 100)
    private String horoscopeDocumentId;

    @Column()
    private Instant consentAt;

    @Enumerated(EnumType.STRING)
    @Column()
    private FranchiseMatrimonyEnums.ConsentMode consentMode;

    @Column(length = 100)
    private String consentEvidenceDocumentId;

    @Column(length = 100)
    private String consentRecordedBy;

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    @Version
    private Long version;

    @PrePersist
    void ensureId() {
        if (id == null) {
            id = UUID.randomUUID().toString();
        }
    }
}
