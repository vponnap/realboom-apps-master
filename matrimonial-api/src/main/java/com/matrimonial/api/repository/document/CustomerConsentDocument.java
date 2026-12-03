package com.matrimonial.api.repository.document;

import com.matrimonial.api.domain.ConsentMethod;
import com.matrimonial.api.domain.ConsentPurpose;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "customer_consents")
@CompoundIndex(name = "ux_cc_customer_purpose", def = "{'customerUserId': 1, 'purpose': 1}", unique = true)
public class CustomerConsentDocument {
    @Id
    private String id;
    private String tenantId;
    private String customerUserId;
    private ConsentPurpose purpose;
    private String noticeVersion;
    private ConsentMethod method;
    private String evidenceDocumentId;
    private Instant otpVerifiedAt;
    private Instant grantedAt;
    private String recordedByUserId;
    private Instant withdrawnAt;
}
