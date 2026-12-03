/** What a customer agreed to (codes of the API; never translated or renamed). */
export type ConsentPurpose = 'PROFILE_CREATE' | 'PROFILE_PUBLISH' | 'CONTACT_VIA_AGENT' | 'SUCCESS_STORY';

/** How a consent was obtained. */
export type ConsentMethod = 'OTP' | 'SIGNED_FORM' | 'IN_APP';

/** One recorded consent of a customer. */
export interface CustomerConsent {
  purpose: ConsentPurpose;
  noticeVersion: string;
  method: ConsentMethod;
  evidenceDocumentId: string | null;
  otpVerifiedAt: string | null;
  grantedAt: string;
  recordedByUserId: string | null;
  withdrawnAt: string | null;
}

/** Body of `POST /agent/customers/{userId}/consent/otp/verify`. */
export interface ConsentOtpVerifyRequest {
  code: string;
  purposes: ConsentPurpose[];
}

/** Body of `POST /agent/customers/{userId}/consent/signed-form`. */
export interface ConsentSignedFormRequest {
  evidenceDocumentId: string;
  purposes: ConsentPurpose[];
}
