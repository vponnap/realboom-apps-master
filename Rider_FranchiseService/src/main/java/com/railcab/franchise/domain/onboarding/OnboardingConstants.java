package com.railcab.franchise.domain.onboarding;

import java.util.Set;

/**
 * Fixed values of franchise onboarding (KYC documents, payout bank account, agreement, activation): limits, value patterns, the
 * message keys the web app translates, field names of validation errors and audit names.
 */
public final class OnboardingConstants {

    // --- Limits -----------------------------------------------------------------------------------------------------------
    public static final int MAX_DOCUMENTS = 20;
    public static final int MAX_DOCUMENT_NUMBER = 50;
    public static final int MAX_FILE_NAME = 255;
    public static final int MAX_CONTENT_TYPE = 100;
    public static final int MAX_HOLDER_NAME = 200;
    public static final int MAX_BANK_NAME = 100;
    public static final int MAX_REASON = 500;
    public static final int MAX_AGREEMENT_NUMBER = 50;
    /** How many trailing characters of a document, account or IBAN number stay visible when it is masked. */
    public static final int VISIBLE_TAIL = 4;
    /** Fixed prefix of a masked KYC document number, so the mask does not tell the number's length. */
    public static final String KYC_MASK_PREFIX = "XXXX";
    public static final char MASK_CHAR = 'X';

    // --- Patterns (applied after normalisation) -----------------------------------------------------------------------------
    /** A KYC document number or an agreement number. */
    public static final String NUMBER_PATTERN = "^[A-Za-z0-9][A-Za-z0-9 ./-]*$";
    /** The id of a file already uploaded to the document service. */
    public static final String DMS_ID_PATTERN = "^[A-Za-z0-9-]{1,64}$";
    public static final String IBAN_PATTERN = "^[A-Z]{2}[0-9]{2}[A-Z0-9]{11,30}$";
    public static final String ACCOUNT_NUMBER_PATTERN = "^[A-Z0-9]{4,34}$";
    public static final String IFSC_PATTERN = "^[A-Z]{4}0[A-Z0-9]{6}$";
    public static final String ABA_PATTERN = "^[0-9]{9}$";
    public static final String SORT_CODE_PATTERN = "^[0-9]{6}$";
    public static final String SWIFT_PATTERN = "^[A-Z]{6}[A-Z0-9]{2}([A-Z0-9]{3})?$";
    /** Spaces and hyphens removed from account numbers, IBANs and routing codes. */
    public static final String ACCOUNT_SEPARATORS_PATTERN = "[\\s-]+";

    /** Countries whose bank accounts are identified by an IBAN (AE and SA require it; the others accept it). */
    public static final Set<String> IBAN_COUNTRIES = Set.of(
            "AE", "SA", "GB",
            // EU
            "AT", "BE", "BG", "HR", "CY", "CZ", "DK", "EE", "FI", "FR", "DE", "GR", "HU", "IE", "IT", "LV", "LT", "LU", "MT", "NL",
            "PL", "PT", "RO", "SK", "SI", "ES", "SE",
            // rest of the EEA
            "IS", "LI", "NO");
    /** Countries where the IBAN is required. */
    public static final Set<String> IBAN_REQUIRED_COUNTRIES = Set.of("AE", "SA");

    public static final String COUNTRY_IN = "IN";
    public static final String COUNTRY_US = "US";
    public static final String COUNTRY_GB = "GB";

    /** Modulus and expected remainder of the ISO 7064 MOD 97-10 IBAN check. */
    public static final int IBAN_MODULUS = 97;
    public static final int IBAN_REMAINDER = 1;
    /** Characters moved from the front of an IBAN to its end before the check. */
    public static final int IBAN_HEAD = 4;

    // --- Message keys (sent as the error message; the web app translates them) ---------------------------------------------
    public static final String INVALID_DOCUMENT_TYPE = "franchiseOnboarding.invalidDocumentType";
    public static final String INVALID_DOCUMENT_NUMBER = "franchiseOnboarding.invalidDocumentNumber";
    public static final String INVALID_DMS_DOCUMENT = "franchiseOnboarding.invalidDmsDocument";
    public static final String TOO_MANY_DOCUMENTS = "franchiseOnboarding.tooManyDocuments";
    public static final String TOO_LONG = "franchiseOnboarding.tooLong";
    public static final String REQUIRED = "franchiseOnboarding.required";
    public static final String INVALID_COUNTRY = "franchiseOnboarding.invalidCountry";
    public static final String INVALID_CURRENCY = "franchiseOnboarding.invalidCurrency";
    public static final String INVALID_IBAN = "franchiseOnboarding.invalidIban";
    public static final String INVALID_ACCOUNT_NUMBER = "franchiseOnboarding.invalidAccountNumber";
    public static final String INVALID_ROUTING_CODE = "franchiseOnboarding.invalidRoutingCode";
    public static final String INVALID_DECISION = "franchiseOnboarding.invalidDecision";
    public static final String REASON_REQUIRED = "franchiseOnboarding.reasonRequired";
    public static final String INVALID_DATE = "franchiseOnboarding.invalidDate";
    public static final String END_BEFORE_START = "franchiseOnboarding.endBeforeStart";
    public static final String SIGNED_IN_FUTURE = "franchiseOnboarding.signedInFuture";
    public static final String INVALID_RENEWAL = "franchiseOnboarding.invalidRenewal";
    public static final String INVALID_AMOUNT = "franchiseOnboarding.invalidAmount";

    public static final String STALE_VERSION = "franchiseOnboarding.staleVersion";
    public static final String DOCUMENT_VERIFIED = "franchiseOnboarding.documentVerified";
    public static final String NO_BANK_ACCOUNT = "franchiseOnboarding.noBankAccount";
    public static final String ALREADY_ACTIVE = "franchiseOnboarding.alreadyActive";
    public static final String INCOMPLETE = "franchiseOnboarding.incomplete";
    /** A suspended or closed franchise adds no agents (one still ONBOARDING may: decision D4, docs/FRANCHISE_PLAN.md). */
    public static final String NOT_OPEN = "franchiseOnboarding.notOpen";

    // --- Field names used in validation errors -----------------------------------------------------------------------------
    public static final String FIELD_TYPE = "type";
    public static final String FIELD_NUMBER = "number";
    public static final String FIELD_DMS_DOCUMENT_ID = "dmsDocumentId";
    public static final String FIELD_FILE_NAME = "fileName";
    public static final String FIELD_CONTENT_TYPE = "contentType";
    public static final String FIELD_KYC_DOCUMENTS = "kycDocuments";
    public static final String FIELD_HOLDER_NAME = "holderName";
    public static final String FIELD_COUNTRY = "country";
    public static final String FIELD_CURRENCY = "currency";
    public static final String FIELD_BANK_NAME = "bankName";
    public static final String FIELD_ACCOUNT_NUMBER = "accountNumber";
    public static final String FIELD_IBAN = "iban";
    public static final String FIELD_ROUTING_CODE = "routingCode";
    public static final String FIELD_PROOF_DMS_DOCUMENT_ID = "proofDmsDocumentId";
    public static final String FIELD_PROOF_FILE_NAME = "proofFileName";
    public static final String FIELD_DECISION = "decision";
    public static final String FIELD_REASON = "reason";
    public static final String FIELD_AGREEMENT_NUMBER = "agreementNumber";
    public static final String FIELD_SIGNED_ON = "signedOn";
    public static final String FIELD_STARTS_ON = "startsOn";
    public static final String FIELD_ENDS_ON = "endsOn";
    public static final String FIELD_RENEWAL = "renewal";
    public static final String FIELD_DEPOSIT_VALUE = "securityDeposit.value";
    public static final String FIELD_DEPOSIT_CODE = "securityDeposit.code";
    public static final String FIELD_SIGNED_COPY_DMS_DOCUMENT_ID = "signedCopyDmsDocumentId";
    public static final String FIELD_SIGNED_COPY_FILE_NAME = "signedCopyFileName";

    // --- Checklist keys, in the order they are listed in "missing" ---------------------------------------------------------
    public static final String CHECK_LEGAL_PROFILE = "legalProfile";
    public static final String CHECK_KYC = "kyc";
    public static final String CHECK_BANK_ACCOUNT = "bankAccount";
    public static final String CHECK_AGREEMENT = "agreement";

    /** The version a bank account or agreement has after its first save. */
    public static final long FIRST_VERSION = 1L;

    // --- Audit ---------------------------------------------------------------------------------------------------------------
    public static final String AUDIT_SUBJECT_DOCUMENT = "FRANCHISE_KYC_DOCUMENT";
    public static final String AUDIT_SUBJECT_BANK_ACCOUNT = "FRANCHISE_BANK_ACCOUNT";
    public static final String AUDIT_SUBJECT_AGREEMENT = "FRANCHISE_AGREEMENT";
    public static final String AUDIT_SUBJECT_FRANCHISE = "FRANCHISE";
    public static final String AUDIT_DOCUMENT_SUBMITTED = "FRANCHISE_KYC_DOCUMENT_SUBMITTED";
    public static final String AUDIT_DOCUMENT_WITHDRAWN = "FRANCHISE_KYC_DOCUMENT_WITHDRAWN";
    public static final String AUDIT_DOCUMENT_REVIEWED = "FRANCHISE_KYC_DOCUMENT_REVIEWED";
    public static final String AUDIT_BANK_ACCOUNT_SAVED = "FRANCHISE_BANK_ACCOUNT_SAVED";
    public static final String AUDIT_BANK_ACCOUNT_REVIEWED = "FRANCHISE_BANK_ACCOUNT_REVIEWED";
    public static final String AUDIT_AGREEMENT_RECORDED = "FRANCHISE_AGREEMENT_RECORDED";
    public static final String AUDIT_FRANCHISE_ACTIVATED = "FRANCHISE_ACTIVATED";

    /** Message of a franchise that the caller may not see (missing, another organization's, or not the owner's). */
    public static final String FRANCHISE_NOT_FOUND = "Franchise not found: ";
    /** Message of a KYC document the franchise does not have. */
    public static final String DOCUMENT_NOT_FOUND = "KYC document not found: ";

    private OnboardingConstants() {
    }
}
