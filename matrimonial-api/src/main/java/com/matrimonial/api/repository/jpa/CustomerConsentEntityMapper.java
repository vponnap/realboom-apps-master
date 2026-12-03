package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.CustomerConsent;
import org.springframework.stereotype.Component;

@Component
class CustomerConsentEntityMapper {

    CustomerConsentEntity toEntity(CustomerConsent c) {
        if (c == null) return null;
        return CustomerConsentEntity.builder()
                .id(c.getId()).tenantId(c.getTenantId()).customerUserId(c.getCustomerUserId()).purpose(c.getPurpose())
                .noticeVersion(c.getNoticeVersion()).method(c.getMethod()).evidenceDocumentId(c.getEvidenceDocumentId())
                .otpVerifiedAt(c.getOtpVerifiedAt()).grantedAt(c.getGrantedAt()).recordedByUserId(c.getRecordedByUserId())
                .withdrawnAt(c.getWithdrawnAt()).build();
    }

    CustomerConsent toDomain(CustomerConsentEntity e) {
        if (e == null) return null;
        return CustomerConsent.builder()
                .id(e.getId()).tenantId(e.getTenantId()).customerUserId(e.getCustomerUserId()).purpose(e.getPurpose())
                .noticeVersion(e.getNoticeVersion()).method(e.getMethod()).evidenceDocumentId(e.getEvidenceDocumentId())
                .otpVerifiedAt(e.getOtpVerifiedAt()).grantedAt(e.getGrantedAt()).recordedByUserId(e.getRecordedByUserId())
                .withdrawnAt(e.getWithdrawnAt()).build();
    }
}
