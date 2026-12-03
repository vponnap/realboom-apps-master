package com.matrimonial.api.dto.franchise;

import com.matrimonial.api.domain.ConsentMethod;
import com.matrimonial.api.domain.ConsentPurpose;
import com.matrimonial.api.domain.CustomerConsent;

import java.time.Instant;

/** One recorded consent. */
public record CustomerConsentResponse(ConsentPurpose purpose, String noticeVersion, ConsentMethod method, String evidenceDocumentId,
                                      Instant otpVerifiedAt, Instant grantedAt, String recordedByUserId, Instant withdrawnAt) {

    public static CustomerConsentResponse of(CustomerConsent c) {
        return new CustomerConsentResponse(c.getPurpose(), c.getNoticeVersion(), c.getMethod(), c.getEvidenceDocumentId(),
                c.getOtpVerifiedAt(), c.getGrantedAt(), c.getRecordedByUserId(), c.getWithdrawnAt());
    }
}
