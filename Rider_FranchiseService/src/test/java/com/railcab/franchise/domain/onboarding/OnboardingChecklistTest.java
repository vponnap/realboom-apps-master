package com.railcab.franchise.domain.onboarding;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.railcab.franchise.domain.legal.AddressKind;
import com.railcab.franchise.domain.legal.LegalEntityType;
import com.railcab.franchise.domain.legal.LegalProfile;

/** The onboarding checklist, canActivate and missing rules for every state, the masks and the owner's view. */
class OnboardingChecklistTest {

    private static final Instant NOW = Instant.parse("2026-11-08T10:00:00Z");

    private static KycDocument doc(KycDocumentType type, ReviewStatus status) {
        return new KycDocument(type + "-" + status, type, "ABCDE1234F", "dms-1", "f.pdf", null, status, null, "u1", NOW, null, null);
    }

    private static LegalProfile profile(String legalName, LegalEntityType type, AddressKind addressKind) {
        List<LegalProfile.Address> addresses = addressKind == null ? List.of()
                : List.of(new LegalProfile.Address(addressKind, "1 Road", null, "Pune", "MH", "411001", "IN"));
        return new LegalProfile(type, legalName, null, null, "IN", false, List.of(), addresses, 1L, NOW, "u1");
    }

    private static BankAccount bank(ReviewStatus status) {
        return new BankAccount("Acme", "IN", "INR", null, "50100012345678", null, "HDFC0001234", RoutingType.IFSC, "dms-2", "c.jpg", status,
                null, null, null, 1L, NOW, "u1");
    }

    private static Agreement agreement() {
        return new Agreement("FA-1", LocalDate.parse("2026-11-01"), LocalDate.parse("2026-11-01"), null, AgreementRenewal.NONE, false,
                new MoneyAmount("INR", new BigDecimal("50000.00")), "dms-3", "a.pdf", 1L, "u2", NOW);
    }

    @Test
    void theLegalProfileIsDoneWithANameATypeAndARegisteredAddress() {
        assertThat(OnboardingChecklist.legalProfileState(profile("Acme", LegalEntityType.LLP, AddressKind.REGISTERED))).isEqualTo(ChecklistState.DONE);
        assertThat(OnboardingChecklist.legalProfileState(profile(null, LegalEntityType.LLP, AddressKind.REGISTERED))).isEqualTo(ChecklistState.MISSING);
        assertThat(OnboardingChecklist.legalProfileState(profile("Acme", null, AddressKind.REGISTERED))).isEqualTo(ChecklistState.MISSING);
        assertThat(OnboardingChecklist.legalProfileState(profile("Acme", LegalEntityType.LLP, AddressKind.OPERATING))).isEqualTo(ChecklistState.MISSING);
        assertThat(OnboardingChecklist.legalProfileState(profile("Acme", LegalEntityType.LLP, null))).isEqualTo(ChecklistState.MISSING);
        assertThat(OnboardingChecklist.legalProfileState(LegalProfile.empty())).isEqualTo(ChecklistState.MISSING);
        assertThat(OnboardingChecklist.legalProfileState(null)).isEqualTo(ChecklistState.MISSING);
    }

    @Test
    void kycIsMissingWithoutDocuments() {
        assertThat(OnboardingChecklist.kycState(List.of())).isEqualTo(ChecklistState.MISSING);
        assertThat(OnboardingChecklist.kycState(null)).isEqualTo(ChecklistState.MISSING);
    }

    @Test
    void kycIsVerifiedOnlyWithAVerifiedIdentityAndAVerifiedAddressProof() {
        assertThat(OnboardingChecklist.kycState(List.of(doc(KycDocumentType.IDENTITY_PROOF, ReviewStatus.VERIFIED),
                doc(KycDocumentType.ADDRESS_PROOF, ReviewStatus.VERIFIED)))).isEqualTo(ChecklistState.VERIFIED);
        // Still verified when other documents wait or were rejected.
        assertThat(OnboardingChecklist.kycState(List.of(doc(KycDocumentType.IDENTITY_PROOF, ReviewStatus.VERIFIED),
                doc(KycDocumentType.ADDRESS_PROOF, ReviewStatus.VERIFIED), doc(KycDocumentType.PHOTO, ReviewStatus.REJECTED),
                doc(KycDocumentType.OTHER, ReviewStatus.SUBMITTED)))).isEqualTo(ChecklistState.VERIFIED);
        // Only one of the two proofs verified, others verified too: not enough.
        assertThat(OnboardingChecklist.kycState(List.of(doc(KycDocumentType.IDENTITY_PROOF, ReviewStatus.VERIFIED),
                doc(KycDocumentType.TAX_CERTIFICATE, ReviewStatus.VERIFIED)))).isEqualTo(ChecklistState.MISSING);
    }

    @Test
    void kycIsRejectedWhenSomethingWasRejectedAndNothingWaits() {
        assertThat(OnboardingChecklist.kycState(List.of(doc(KycDocumentType.IDENTITY_PROOF, ReviewStatus.REJECTED)))).isEqualTo(ChecklistState.REJECTED);
        assertThat(OnboardingChecklist.kycState(List.of(doc(KycDocumentType.IDENTITY_PROOF, ReviewStatus.VERIFIED),
                doc(KycDocumentType.ADDRESS_PROOF, ReviewStatus.REJECTED)))).isEqualTo(ChecklistState.REJECTED);
    }

    @Test
    void kycIsSubmittedWhileADocumentWaits() {
        assertThat(OnboardingChecklist.kycState(List.of(doc(KycDocumentType.IDENTITY_PROOF, ReviewStatus.SUBMITTED)))).isEqualTo(ChecklistState.SUBMITTED);
        assertThat(OnboardingChecklist.kycState(List.of(doc(KycDocumentType.IDENTITY_PROOF, ReviewStatus.REJECTED),
                doc(KycDocumentType.IDENTITY_PROOF, ReviewStatus.SUBMITTED)))).isEqualTo(ChecklistState.SUBMITTED);
    }

    @ParameterizedTest
    @EnumSource(ReviewStatus.class)
    void theBankAccountItemIsTheAccountsStatus(ReviewStatus status) {
        assertThat(OnboardingChecklist.of(null, List.of(), bank(status), null).bankAccount().name()).isEqualTo(status.name());
        assertThat(OnboardingChecklist.of(null, List.of(), null, null).bankAccount()).isEqualTo(ChecklistState.MISSING);
    }

    @Test
    void theAgreementIsDoneOnceRecorded() {
        assertThat(OnboardingChecklist.of(null, List.of(), null, agreement()).agreement()).isEqualTo(ChecklistState.DONE);
        assertThat(OnboardingChecklist.of(null, List.of(), null, null).agreement()).isEqualTo(ChecklistState.MISSING);
    }

    @Test
    void missingListsTheIncompleteItemsInChecklistOrder() {
        OnboardingChecklist nothing = OnboardingChecklist.of(null, List.of(), null, null);
        assertThat(nothing.missing()).containsExactly("legalProfile", "kyc", "bankAccount", "agreement");
        assertThat(nothing.complete()).isFalse();

        OnboardingChecklist partly = new OnboardingChecklist(ChecklistState.DONE, ChecklistState.SUBMITTED, ChecklistState.VERIFIED,
                ChecklistState.MISSING);
        assertThat(partly.missing()).containsExactly("kyc", "agreement");
        assertThat(new OnboardingChecklist(ChecklistState.DONE, ChecklistState.VERIFIED, ChecklistState.REJECTED, ChecklistState.DONE)
                .missing()).containsExactly("bankAccount");
    }

    @Test
    void canActivateNeedsEveryItemAndAFranchiseStillOnboarding() {
        OnboardingChecklist complete = OnboardingChecklist.of(profile("Acme", LegalEntityType.LLP, AddressKind.REGISTERED),
                List.of(doc(KycDocumentType.IDENTITY_PROOF, ReviewStatus.VERIFIED), doc(KycDocumentType.ADDRESS_PROOF, ReviewStatus.VERIFIED)),
                bank(ReviewStatus.VERIFIED), agreement());

        assertThat(complete.missing()).isEmpty();
        assertThat(complete.canActivate(OnboardingStatus.ONBOARDING)).isTrue();
        assertThat(complete.canActivate(OnboardingStatus.ONBOARDED)).as("already active").isFalse();
        assertThat(OnboardingChecklist.of(profile("Acme", LegalEntityType.LLP, AddressKind.REGISTERED),
                List.of(doc(KycDocumentType.IDENTITY_PROOF, ReviewStatus.VERIFIED), doc(KycDocumentType.ADDRESS_PROOF, ReviewStatus.VERIFIED)),
                bank(ReviewStatus.SUBMITTED), agreement()).canActivate(OnboardingStatus.ONBOARDING)).isFalse();
    }

    @Test
    void kycNumbersShowTheirLastFourBehindAFixedPrefix() {
        assertThat(OnboardingMasks.kycNumber("ABCDE1234F")).isEqualTo("XXXX234F");
        assertThat(OnboardingMasks.kycNumber("12345")).isEqualTo("XXXX2345");
        assertThat(OnboardingMasks.kycNumber("1234")).isEqualTo("XXXX");
        assertThat(OnboardingMasks.kycNumber("12")).isEqualTo("XX");
        assertThat(OnboardingMasks.kycNumber(null)).isNull();
    }

    @Test
    void accountNumbersShowOnlyTheirLastFour() {
        assertThat(OnboardingMasks.tail("50100012345678")).isEqualTo("XXXXXXXXXX5678");
        assertThat(OnboardingMasks.tail("1234")).isEqualTo("XXXX");
        assertThat(OnboardingMasks.tail(null)).isNull();
    }

    @Test
    void theOwnersViewMasksTheBankAccountAndEveryViewMasksKycNumbers() {
        BankAccount withIban = new BankAccount("Acme", "AE", "AED", null, null, "AE070331234567890123456", null, null, "dms-2", "c.jpg",
                ReviewStatus.SUBMITTED, null, null, null, 1L, NOW, "u1");
        OnboardingChecklist checklist = OnboardingChecklist.of(null, List.of(), withIban, null);
        OnboardingView admin = OnboardingView.of("f1", "RBM-00001", new ActivationState(OnboardingStatus.ONBOARDING, null, null), checklist,
                List.of(doc(KycDocumentType.IDENTITY_PROOF, ReviewStatus.SUBMITTED)), withIban, null);

        assertThat(admin.kycDocuments().get(0).number()).isEqualTo("XXXX234F");
        assertThat(admin.bankAccount().iban()).isEqualTo("AE070331234567890123456");
        assertThat(admin.canActivate()).isFalse();
        assertThat(admin.missing()).containsExactly("legalProfile", "kyc", "bankAccount", "agreement");

        OnboardingView owner = admin.forOwner();
        assertThat(owner.bankAccount().iban()).isEqualTo("XXXXXXXXXXXXXXXXXXX3456");
        assertThat(owner.bankAccount().accountNumber()).isNull();
        assertThat(owner.kycDocuments().get(0).number()).isEqualTo("XXXX234F");
        assertThat(owner.checklist()).isEqualTo(admin.checklist());

        OnboardingView none = OnboardingView.of("f1", "RBM-00001", new ActivationState(OnboardingStatus.ONBOARDED, NOW, "a1"), checklist,
                List.of(), null, null);
        assertThat(none.forOwner().bankAccount()).isNull();
        assertThat(none.activatedBy()).isEqualTo("a1");
    }

    @Test
    void anIncompleteActivationCarriesTheMissingItems() {
        OnboardingIncompleteException e = new OnboardingIncompleteException(List.of("kyc"));
        assertThat(e.missing()).containsExactly("kyc");
        assertThat(e.getMessage()).isEqualTo(OnboardingConstants.INCOMPLETE);
        assertThat(new OnboardingIncompleteException(null).missing()).isEmpty();
    }
}
