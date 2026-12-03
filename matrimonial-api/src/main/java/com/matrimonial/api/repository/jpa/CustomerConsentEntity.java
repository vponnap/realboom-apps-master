package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.ConsentMethod;
import com.matrimonial.api.domain.ConsentPurpose;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "customer_consents")
public class CustomerConsentEntity {

    @Id
    private String id;
    private String tenantId;
    private String customerUserId;
    @Enumerated(EnumType.STRING)
    private ConsentPurpose purpose;
    private String noticeVersion;
    @Enumerated(EnumType.STRING)
    private ConsentMethod method;
    private String evidenceDocumentId;
    private Instant otpVerifiedAt;
    private Instant grantedAt;
    private String recordedByUserId;
    private Instant withdrawnAt;

    @PrePersist
    void ensureId() {
        if (id == null) {
            id = UUID.randomUUID().toString();
        }
    }
}
