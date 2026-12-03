package com.matrimonial.api.repository.mapper;

import com.matrimonial.api.domain.CustomerConsent;
import com.matrimonial.api.repository.document.CustomerConsentDocument;
import org.springframework.stereotype.Component;

@Component
public class CustomerConsentMapper {

    public CustomerConsentDocument toDocument(CustomerConsent c) {
        if (c == null) return null;
        return CustomerConsentDocument.builder()
                .id(c.getId()).tenantId(c.getTenantId()).customerUserId(c.getCustomerUserId()).purpose(c.getPurpose())
                .noticeVersion(c.getNoticeVersion()).method(c.getMethod()).evidenceDocumentId(c.getEvidenceDocumentId())
                .otpVerifiedAt(c.getOtpVerifiedAt()).grantedAt(c.getGrantedAt()).recordedByUserId(c.getRecordedByUserId())
                .withdrawnAt(c.getWithdrawnAt()).build();
    }

    public CustomerConsent toDomain(CustomerConsentDocument d) {
        if (d == null) return null;
        return CustomerConsent.builder()
                .id(d.getId()).tenantId(d.getTenantId()).customerUserId(d.getCustomerUserId()).purpose(d.getPurpose())
                .noticeVersion(d.getNoticeVersion()).method(d.getMethod()).evidenceDocumentId(d.getEvidenceDocumentId())
                .otpVerifiedAt(d.getOtpVerifiedAt()).grantedAt(d.getGrantedAt()).recordedByUserId(d.getRecordedByUserId())
                .withdrawnAt(d.getWithdrawnAt()).build();
    }
}
