package com.railcab.franchise.domain.onboarding;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** The pure onboarding validators: KYC documents, reviews, bank account rules per country, IBAN check digits and agreements. */
class OnboardingRulesTest {

    private static final Instant NOW = Instant.parse("2026-11-08T10:00:00Z");
    private static final LocalDate TODAY = LocalDate.parse("2026-11-08");
    private static final String DMS = "0b6f3c1e-1a2b-4c3d-9e8f-001122334455";

    private static void assertInvalid(Runnable call, String field, String key) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(OnboardingValidationException.class, e -> {
            assertThat(e.field()).isEqualTo(field);
            assertThat(e.messageKey()).isEqualTo(key);
        });
    }

    @Nested
    class Documents {

        private KycDocumentDraft draft(String type, String number, String dms, String fileName, String contentType) {
            return new KycDocumentDraft(type, number, dms, fileName, contentType);
        }

        @Test
        void aValidDocumentIsNormalisedAndSubmitted() {
            KycDocument d = OnboardingRules.document(draft(" identity_proof ", " ABCDE1234F ", DMS, " pan.pdf ", "application/pdf"), "d1", "u1", NOW);

            assertThat(d.id()).isEqualTo("d1");
            assertThat(d.type()).isEqualTo(KycDocumentType.IDENTITY_PROOF);
            assertThat(d.number()).isEqualTo("ABCDE1234F");
            assertThat(d.dmsDocumentId()).isEqualTo(DMS);
            assertThat(d.fileName()).isEqualTo("pan.pdf");
            assertThat(d.contentType()).isEqualTo("application/pdf");
            assertThat(d.status()).isEqualTo(ReviewStatus.SUBMITTED);
            assertThat(d.submittedBy()).isEqualTo("u1");
            assertThat(d.submittedAt()).isEqualTo(NOW);
            assertThat(d.reviewedBy()).isNull();
            assertThat(d.rejectReason()).isNull();
        }

        @Test
        void theNumberAndContentTypeAreOptional() {
            KycDocument d = OnboardingRules.document(draft("PHOTO", "  ", DMS, "me.jpg", null), "d1", "u1", NOW);

            assertThat(d.number()).isNull();
            assertThat(d.contentType()).isNull();
        }

        @ParameterizedTest
        @ValueSource(strings = {"PASSPORT", "", "identity proof"})
        void anUnknownOrMissingTypeIsRefused(String type) {
            assertInvalid(() -> OnboardingRules.document(draft(type, null, DMS, "a.pdf", null), "d1", "u1", NOW),
                    OnboardingConstants.FIELD_TYPE, OnboardingConstants.INVALID_DOCUMENT_TYPE);
            assertInvalid(() -> OnboardingRules.document(null, "d1", "u1", NOW), OnboardingConstants.FIELD_TYPE,
                    OnboardingConstants.INVALID_DOCUMENT_TYPE);
        }

        @ParameterizedTest
        @ValueSource(strings = {"-ABC", "AB#12", "ab_12", ".123"})
        void aMalformedNumberIsRefused(String number) {
            assertInvalid(() -> OnboardingRules.document(draft("OTHER", number, DMS, "a.pdf", null), "d1", "u1", NOW),
                    OnboardingConstants.FIELD_NUMBER, OnboardingConstants.INVALID_DOCUMENT_NUMBER);
        }

        @Test
        void aNumberWithSpacesDotsSlashesAndHyphensIsAccepted() {
            assertThat(OnboardingRules.document(draft("OTHER", "1234 5678/9.0-A", DMS, "a.pdf", null), "d1", "u1", NOW).number())
                    .isEqualTo("1234 5678/9.0-A");
        }

        @Test
        void tooLongValuesAreRefused() {
            assertInvalid(() -> OnboardingRules.document(draft("OTHER", "A".repeat(51), DMS, "a.pdf", null), "d1", "u1", NOW),
                    OnboardingConstants.FIELD_NUMBER, OnboardingConstants.TOO_LONG);
            assertInvalid(() -> OnboardingRules.document(draft("OTHER", null, DMS, "a".repeat(256), null), "d1", "u1", NOW),
                    OnboardingConstants.FIELD_FILE_NAME, OnboardingConstants.TOO_LONG);
            assertInvalid(() -> OnboardingRules.document(draft("OTHER", null, DMS, "a.pdf", "x".repeat(101)), "d1", "u1", NOW),
                    OnboardingConstants.FIELD_CONTENT_TYPE, OnboardingConstants.TOO_LONG);
            assertThat(OnboardingRules.document(draft("OTHER", "A".repeat(50), DMS, "a".repeat(255), "x".repeat(100)), "d1", "u1", NOW)
                    .number()).hasSize(50);
        }

        @Test
        void theDmsIdIsRequiredAndMustLookLikeAnId() {
            assertInvalid(() -> OnboardingRules.document(draft("OTHER", null, null, "a.pdf", null), "d1", "u1", NOW),
                    OnboardingConstants.FIELD_DMS_DOCUMENT_ID, OnboardingConstants.REQUIRED);
            assertInvalid(() -> OnboardingRules.document(draft("OTHER", null, "../etc/passwd", "a.pdf", null), "d1", "u1", NOW),
                    OnboardingConstants.FIELD_DMS_DOCUMENT_ID, OnboardingConstants.INVALID_DMS_DOCUMENT);
            assertInvalid(() -> OnboardingRules.document(draft("OTHER", null, "a".repeat(65), "a.pdf", null), "d1", "u1", NOW),
                    OnboardingConstants.FIELD_DMS_DOCUMENT_ID, OnboardingConstants.INVALID_DMS_DOCUMENT);
        }

        @Test
        void theFileNameIsRequired() {
            assertInvalid(() -> OnboardingRules.document(draft("OTHER", null, DMS, " ", null), "d1", "u1", NOW),
                    OnboardingConstants.FIELD_FILE_NAME, OnboardingConstants.REQUIRED);
        }

        @Test
        void atMostTwentyDocuments() {
            OnboardingRules.requireRoomForDocument(19);
            assertInvalid(() -> OnboardingRules.requireRoomForDocument(20), OnboardingConstants.FIELD_KYC_DOCUMENTS,
                    OnboardingConstants.TOO_MANY_DOCUMENTS);
        }
    }

    @Nested
    class Reviews {

        @Test
        void verifyIgnoresTheReason() {
            Review r = OnboardingRules.review(" verify ", "whatever");
            assertThat(r.decision()).isEqualTo(ReviewDecision.VERIFY);
            assertThat(r.result()).isEqualTo(ReviewStatus.VERIFIED);
            assertThat(r.reason()).isNull();
        }

        @Test
        void rejectNeedsAReasonOfAtMost500Characters() {
            Review r = OnboardingRules.review("REJECT", "  Blurred copy  ");
            assertThat(r.result()).isEqualTo(ReviewStatus.REJECTED);
            assertThat(r.reason()).isEqualTo("Blurred copy");
            assertInvalid(() -> OnboardingRules.review("REJECT", "  "), OnboardingConstants.FIELD_REASON, OnboardingConstants.REASON_REQUIRED);
            assertInvalid(() -> OnboardingRules.review("REJECT", "x".repeat(501)), OnboardingConstants.FIELD_REASON, OnboardingConstants.TOO_LONG);
        }

        @ParameterizedTest
        @ValueSource(strings = {"APPROVE", ""})
        void anUnknownDecisionIsRefused(String decision) {
            assertInvalid(() -> OnboardingRules.review(decision, "r"), OnboardingConstants.FIELD_DECISION, OnboardingConstants.INVALID_DECISION);
            assertInvalid(() -> OnboardingRules.review(null, "r"), OnboardingConstants.FIELD_DECISION, OnboardingConstants.INVALID_DECISION);
        }
    }

    @Nested
    class BankAccounts {

        private BankAccountDraft draft(String country, String currency, String accountNumber, String iban, String routingCode) {
            return new BankAccountDraft("Acme Pvt Ltd", country, currency, "HDFC Bank", accountNumber, iban, routingCode, DMS, "cheque.jpg", null);
        }

        @Test
        void anIndianAccountNeedsAnIfscAndIsNormalised() {
            BankAccount a = OnboardingRules.bankAccount(new BankAccountDraft(" Acme Pvt Ltd ", " in ", " inr ", " ", "5010 0012-345678", null,
                    " hdfc0001234 ", DMS, "cheque.jpg", 3L));

            assertThat(a.holderName()).isEqualTo("Acme Pvt Ltd");
            assertThat(a.country()).isEqualTo("IN");
            assertThat(a.currency()).isEqualTo("INR");
            assertThat(a.bankName()).isNull();
            assertThat(a.accountNumber()).isEqualTo("50100012345678");
            assertThat(a.iban()).isNull();
            assertThat(a.routingCode()).isEqualTo("HDFC0001234");
            assertThat(a.routingType()).isEqualTo(RoutingType.IFSC);
            assertThat(a.status()).isEqualTo(ReviewStatus.SUBMITTED);
            assertThat(a.version()).isNull();
            assertThat(a.reviewedBy()).isNull();

            assertInvalid(() -> OnboardingRules.bankAccount(draft("IN", "INR", "50100012345678", null, null)),
                    OnboardingConstants.FIELD_ROUTING_CODE, OnboardingConstants.REQUIRED);
            assertInvalid(() -> OnboardingRules.bankAccount(draft("IN", "INR", "50100012345678", null, "HDFC1001234")),
                    OnboardingConstants.FIELD_ROUTING_CODE, OnboardingConstants.INVALID_ROUTING_CODE);
        }

        @Test
        void anAmericanAccountNeedsANineDigitAbaNumber() {
            assertThat(OnboardingRules.bankAccount(draft("US", "USD", "000123456789", null, "021000021")).routingType()).isEqualTo(RoutingType.ABA);
            assertInvalid(() -> OnboardingRules.bankAccount(draft("US", "USD", "000123456789", null, null)),
                    OnboardingConstants.FIELD_ROUTING_CODE, OnboardingConstants.REQUIRED);
            assertInvalid(() -> OnboardingRules.bankAccount(draft("US", "USD", "000123456789", null, "02100002")),
                    OnboardingConstants.FIELD_ROUTING_CODE, OnboardingConstants.INVALID_ROUTING_CODE);
        }

        @Test
        void aBritishAccountNeedsASortCodeUnlessAnIbanIsGiven() {
            BankAccount local = OnboardingRules.bankAccount(draft("GB", "GBP", "31926819", null, "60-16-13"));
            assertThat(local.routingCode()).isEqualTo("601613");
            assertThat(local.routingType()).isEqualTo(RoutingType.SORT_CODE);
            assertInvalid(() -> OnboardingRules.bankAccount(draft("GB", "GBP", "31926819", null, null)),
                    OnboardingConstants.FIELD_ROUTING_CODE, OnboardingConstants.REQUIRED);
            assertInvalid(() -> OnboardingRules.bankAccount(draft("GB", "GBP", "31926819", null, "6016")),
                    OnboardingConstants.FIELD_ROUTING_CODE, OnboardingConstants.INVALID_ROUTING_CODE);

            BankAccount byIban = OnboardingRules.bankAccount(draft("GB", "GBP", null, "gb82 west 1234 5698 7654 32", null));
            assertThat(byIban.iban()).isEqualTo("GB82WEST12345698765432");
            assertThat(byIban.accountNumber()).isNull();
            assertThat(byIban.routingCode()).isNull();
            assertThat(byIban.routingType()).isNull();
        }

        @Test
        void otherCountriesTakeAnOptionalSwiftCode() {
            BankAccount none = OnboardingRules.bankAccount(draft("SG", "SGD", "1234567890", null, null));
            assertThat(none.routingCode()).isNull();
            assertThat(none.routingType()).isNull();
            assertThat(OnboardingRules.bankAccount(draft("SG", "SGD", "1234567890", null, "DBSSSGSG")).routingType()).isEqualTo(RoutingType.SWIFT);
            assertThat(OnboardingRules.bankAccount(draft("SG", "SGD", "1234567890", null, "DBSSSGSGXXX")).routingCode()).isEqualTo("DBSSSGSGXXX");
            assertInvalid(() -> OnboardingRules.bankAccount(draft("SG", "SGD", "1234567890", null, "DBSS1GSG")),
                    OnboardingConstants.FIELD_ROUTING_CODE, OnboardingConstants.INVALID_ROUTING_CODE);
        }

        @ParameterizedTest
        @CsvSource({"AE,AED,AE070331234567890123456", "SA,SAR,SA0380000000608010167519", "DE,EUR,DE89370400440532013000",
                "FR,EUR,FR1420041010050500013M02606", "GB,GBP,GB82WEST12345698765432"})
        void aValidIbanIsAccepted(String country, String currency, String iban) {
            BankAccount a = OnboardingRules.bankAccount(draft(country, currency, null, iban, null));
            assertThat(a.iban()).isEqualTo(iban);
            assertThat(a.accountNumber()).isNull();
        }

        @ParameterizedTest
        @ValueSource(strings = {"GB82WEST12345698765431", "GB82WEST1234", "1282WEST12345698765432", "GB8WEST12345698765432"})
        void anIbanWithWrongCheckDigitsOrShapeIsRefused(String iban) {
            assertInvalid(() -> OnboardingRules.bankAccount(draft("GB", "GBP", null, iban, null)), OnboardingConstants.FIELD_IBAN,
                    OnboardingConstants.INVALID_IBAN);
        }

        @ParameterizedTest
        @CsvSource({"AE,AED", "SA,SAR"})
        void theEmiratesAndSaudiArabiaRequireAnIban(String country, String currency) {
            assertInvalid(() -> OnboardingRules.bankAccount(draft(country, currency, "1234567890", null, null)), OnboardingConstants.FIELD_IBAN,
                    OnboardingConstants.REQUIRED);
        }

        @Test
        void aEuropeanAccountWithoutAnIbanNeedsAnAccountNumber() {
            assertThat(OnboardingRules.bankAccount(draft("DE", "EUR", "0532013000", null, "COBADEFFXXX")).routingType()).isEqualTo(RoutingType.SWIFT);
            assertInvalid(() -> OnboardingRules.bankAccount(draft("DE", "EUR", null, null, null)), OnboardingConstants.FIELD_ACCOUNT_NUMBER,
                    OnboardingConstants.REQUIRED);
        }

        @Test
        void anIbanIsRefusedForACountryWithoutIbans() {
            assertInvalid(() -> OnboardingRules.bankAccount(draft("IN", "INR", "50100012345678", "GB82WEST12345698765432", "HDFC0001234")),
                    OnboardingConstants.FIELD_IBAN, OnboardingConstants.INVALID_IBAN);
        }

        @ParameterizedTest
        @ValueSource(strings = {"123", "ABC_123", "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"})
        void aMalformedAccountNumberIsRefused(String accountNumber) {
            assertInvalid(() -> OnboardingRules.bankAccount(draft("IN", "INR", accountNumber, null, "HDFC0001234")),
                    OnboardingConstants.FIELD_ACCOUNT_NUMBER, OnboardingConstants.INVALID_ACCOUNT_NUMBER);
        }

        @Test
        void holderCountryCurrencyAndProofAreRequiredAndChecked() {
            assertInvalid(() -> OnboardingRules.bankAccount(null), OnboardingConstants.FIELD_HOLDER_NAME, OnboardingConstants.REQUIRED);
            assertInvalid(() -> OnboardingRules.bankAccount(new BankAccountDraft("x".repeat(201), "IN", "INR", null, "123456", null,
                    "HDFC0001234", DMS, "c.jpg", null)), OnboardingConstants.FIELD_HOLDER_NAME, OnboardingConstants.TOO_LONG);
            assertInvalid(() -> OnboardingRules.bankAccount(new BankAccountDraft("A", "IN", "INR", "b".repeat(101), "123456", null,
                    "HDFC0001234", DMS, "c.jpg", null)), OnboardingConstants.FIELD_BANK_NAME, OnboardingConstants.TOO_LONG);
            assertInvalid(() -> OnboardingRules.bankAccount(draft(null, "INR", "123456", null, "HDFC0001234")), OnboardingConstants.FIELD_COUNTRY,
                    OnboardingConstants.REQUIRED);
            assertInvalid(() -> OnboardingRules.bankAccount(draft("XX", "INR", "123456", null, "HDFC0001234")), OnboardingConstants.FIELD_COUNTRY,
                    OnboardingConstants.INVALID_COUNTRY);
            assertInvalid(() -> OnboardingRules.bankAccount(draft("IN", null, "123456", null, "HDFC0001234")), OnboardingConstants.FIELD_CURRENCY,
                    OnboardingConstants.REQUIRED);
            assertInvalid(() -> OnboardingRules.bankAccount(draft("IN", "RUPEE", "123456", null, "HDFC0001234")), OnboardingConstants.FIELD_CURRENCY,
                    OnboardingConstants.INVALID_CURRENCY);
            assertInvalid(() -> OnboardingRules.bankAccount(new BankAccountDraft("A", "IN", "INR", null, "123456", null, "HDFC0001234", null,
                    "c.jpg", null)), OnboardingConstants.FIELD_PROOF_DMS_DOCUMENT_ID, OnboardingConstants.REQUIRED);
            assertInvalid(() -> OnboardingRules.bankAccount(new BankAccountDraft("A", "IN", "INR", null, "123456", null, "HDFC0001234", "a b",
                    "c.jpg", null)), OnboardingConstants.FIELD_PROOF_DMS_DOCUMENT_ID, OnboardingConstants.INVALID_DMS_DOCUMENT);
            assertInvalid(() -> OnboardingRules.bankAccount(new BankAccountDraft("A", "IN", "INR", null, "123456", null, "HDFC0001234", DMS,
                    null, null)), OnboardingConstants.FIELD_PROOF_FILE_NAME, OnboardingConstants.REQUIRED);
        }

        @Test
        void theRoutingTypeFollowsTheCountry() {
            assertThat(OnboardingRules.routingType("IN")).isEqualTo(RoutingType.IFSC);
            assertThat(OnboardingRules.routingType("US")).isEqualTo(RoutingType.ABA);
            assertThat(OnboardingRules.routingType("GB")).isEqualTo(RoutingType.SORT_CODE);
            assertThat(OnboardingRules.routingType("AE")).isEqualTo(RoutingType.SWIFT);
        }
    }

    @Nested
    class Ibans {

        @Test
        void checkDigitsAreVerified() {
            assertThat(Iban.isValid("GB82WEST12345698765432")).isTrue();
            assertThat(Iban.isValid("GB82WEST12345698765431")).isFalse();
            assertThat(Iban.isValid("GB28WEST12345698765432")).isFalse();
            assertThat(Iban.isValid(null)).isFalse();
            assertThat(Iban.isValid("gb82west12345698765432")).as("normalised input only").isFalse();
        }
    }

    @Nested
    class Agreements {

        private AgreementDraft draft(String signedOn, String startsOn, String endsOn, String renewal, MoneyAmount deposit) {
            return new AgreementDraft(" FA-2026-001 ", signedOn, startsOn, endsOn, renewal, true, deposit, DMS, "agreement.pdf", null);
        }

        @Test
        void aValidAgreementIsNormalised() {
            Agreement a = OnboardingRules.agreement(draft("2026-11-01", "2026-11-01", "2029-10-31", "by_notice",
                    new MoneyAmount("inr", new BigDecimal("50000"))), TODAY);

            assertThat(a.agreementNumber()).isEqualTo("FA-2026-001");
            assertThat(a.signedOn()).isEqualTo(LocalDate.parse("2026-11-01"));
            assertThat(a.endsOn()).isEqualTo(LocalDate.parse("2029-10-31"));
            assertThat(a.renewal()).isEqualTo(AgreementRenewal.BY_NOTICE);
            assertThat(a.exclusiveTerritory()).isTrue();
            assertThat(a.securityDeposit().code()).isEqualTo("INR");
            assertThat(a.securityDeposit().value()).isEqualTo(new BigDecimal("50000.00"));
            assertThat(a.version()).isNull();
        }

        @Test
        void signedTodayIsAcceptedAndSignedTomorrowIsRefused() {
            assertThat(OnboardingRules.agreement(draft("2026-11-08", "2026-12-01", null, "NONE", null), TODAY).signedOn()).isEqualTo(TODAY);
            assertInvalid(() -> OnboardingRules.agreement(draft("2026-11-09", "2026-12-01", null, "NONE", null), TODAY),
                    OnboardingConstants.FIELD_SIGNED_ON, OnboardingConstants.SIGNED_IN_FUTURE);
        }

        @Test
        void theEndMayEqualButNotPrecedeTheStart() {
            assertThat(OnboardingRules.agreement(draft("2026-11-01", "2026-11-01", "2026-11-01", "AUTO", null), TODAY).endsOn())
                    .isEqualTo(LocalDate.parse("2026-11-01"));
            assertInvalid(() -> OnboardingRules.agreement(draft("2026-11-01", "2026-11-02", "2026-11-01", "AUTO", null), TODAY),
                    OnboardingConstants.FIELD_ENDS_ON, OnboardingConstants.END_BEFORE_START);
        }

        @Test
        void datesMustBeIsoAndTheRequiredOnesPresent() {
            assertInvalid(() -> OnboardingRules.agreement(draft("01/11/2026", "2026-11-01", null, "AUTO", null), TODAY),
                    OnboardingConstants.FIELD_SIGNED_ON, OnboardingConstants.INVALID_DATE);
            assertInvalid(() -> OnboardingRules.agreement(draft("2026-11-01", "2026-02-30", null, "AUTO", null), TODAY),
                    OnboardingConstants.FIELD_STARTS_ON, OnboardingConstants.INVALID_DATE);
            assertInvalid(() -> OnboardingRules.agreement(draft(null, "2026-11-01", null, "AUTO", null), TODAY),
                    OnboardingConstants.FIELD_SIGNED_ON, OnboardingConstants.REQUIRED);
            assertInvalid(() -> OnboardingRules.agreement(draft("2026-11-01", " ", null, "AUTO", null), TODAY),
                    OnboardingConstants.FIELD_STARTS_ON, OnboardingConstants.REQUIRED);
            assertInvalid(() -> OnboardingRules.agreement(draft("2026-11-01", "2026-11-01", "soon", "AUTO", null), TODAY),
                    OnboardingConstants.FIELD_ENDS_ON, OnboardingConstants.INVALID_DATE);
        }

        @Test
        void renewalIsRequiredAndMustBeKnown() {
            assertInvalid(() -> OnboardingRules.agreement(draft("2026-11-01", "2026-11-01", null, null, null), TODAY),
                    OnboardingConstants.FIELD_RENEWAL, OnboardingConstants.REQUIRED);
            assertInvalid(() -> OnboardingRules.agreement(draft("2026-11-01", "2026-11-01", null, "YEARLY", null), TODAY),
                    OnboardingConstants.FIELD_RENEWAL, OnboardingConstants.INVALID_RENEWAL);
        }

        @Test
        void theNumberCopyAndFileNameAreRequiredAndChecked() {
            assertInvalid(() -> OnboardingRules.agreement(null, TODAY), OnboardingConstants.FIELD_AGREEMENT_NUMBER, OnboardingConstants.REQUIRED);
            assertInvalid(() -> OnboardingRules.agreement(new AgreementDraft("#1", "2026-11-01", "2026-11-01", null, "AUTO", null, null, DMS,
                    "a.pdf", null), TODAY), OnboardingConstants.FIELD_AGREEMENT_NUMBER, OnboardingConstants.INVALID_DOCUMENT_NUMBER);
            assertInvalid(() -> OnboardingRules.agreement(new AgreementDraft("A".repeat(51), "2026-11-01", "2026-11-01", null, "AUTO", null,
                    null, DMS, "a.pdf", null), TODAY), OnboardingConstants.FIELD_AGREEMENT_NUMBER, OnboardingConstants.TOO_LONG);
            assertInvalid(() -> OnboardingRules.agreement(new AgreementDraft("FA-1", "2026-11-01", "2026-11-01", null, "AUTO", null, null,
                    null, "a.pdf", null), TODAY), OnboardingConstants.FIELD_SIGNED_COPY_DMS_DOCUMENT_ID, OnboardingConstants.REQUIRED);
            assertInvalid(() -> OnboardingRules.agreement(new AgreementDraft("FA-1", "2026-11-01", "2026-11-01", null, "AUTO", null, null,
                    DMS, "a".repeat(256), null), TODAY), OnboardingConstants.FIELD_SIGNED_COPY_FILE_NAME, OnboardingConstants.TOO_LONG);
            Agreement noExclusivity = OnboardingRules.agreement(new AgreementDraft("FA-1", "2026-11-01", "2026-11-01", null, "AUTO", null,
                    null, DMS, "a.pdf", null), TODAY);
            assertThat(noExclusivity.exclusiveTerritory()).as("defaults to false").isFalse();
            assertThat(noExclusivity.securityDeposit()).isNull();
        }

        @ParameterizedTest
        @CsvSource({"INR,100.50,100.50", "INR,0,0.00", "JPY,5000,5000", "KWD,1.234,1.234", "USD,10.500,10.50"})
        void aDepositMayHaveAsManyDecimalsAsItsCurrency(String currency, String value, String expected) {
            Agreement a = OnboardingRules.agreement(draft("2026-11-01", "2026-11-01", null, "NONE",
                    new MoneyAmount(currency, new BigDecimal(value))), TODAY);
            assertThat(a.securityDeposit().value()).isEqualTo(new BigDecimal(expected));
        }

        @ParameterizedTest
        @CsvSource({"INR,100.505", "JPY,5000.5", "KWD,1.2345", "INR,-1"})
        void aDepositWithTooManyDecimalsOrBelowZeroIsRefused(String currency, String value) {
            assertInvalid(() -> OnboardingRules.agreement(draft("2026-11-01", "2026-11-01", null, "NONE",
                    new MoneyAmount(currency, new BigDecimal(value))), TODAY), OnboardingConstants.FIELD_DEPOSIT_VALUE,
                    OnboardingConstants.INVALID_AMOUNT);
        }

        @Test
        void aDepositNeedsARealCurrencyAndAValue() {
            assertInvalid(() -> OnboardingRules.agreement(draft("2026-11-01", "2026-11-01", null, "NONE",
                    new MoneyAmount("XYZ", BigDecimal.ONE)), TODAY), OnboardingConstants.FIELD_DEPOSIT_CODE, OnboardingConstants.INVALID_CURRENCY);
            assertInvalid(() -> OnboardingRules.agreement(draft("2026-11-01", "2026-11-01", null, "NONE",
                    new MoneyAmount(null, BigDecimal.ONE)), TODAY), OnboardingConstants.FIELD_DEPOSIT_CODE, OnboardingConstants.REQUIRED);
            assertInvalid(() -> OnboardingRules.agreement(draft("2026-11-01", "2026-11-01", null, "NONE",
                    new MoneyAmount("INR", null)), TODAY), OnboardingConstants.FIELD_DEPOSIT_VALUE, OnboardingConstants.REQUIRED);
            assertThat(OnboardingRules.agreement(draft("2026-11-01", "2026-11-01", null, "NONE", new MoneyAmount(" ", null)), TODAY)
                    .securityDeposit()).as("an empty deposit is none").isNull();
        }
    }
}
