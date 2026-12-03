package com.railcab.franchise.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.FranchiseModels.FranchiseView;
import com.railcab.franchise.domain.FranchiseStore;
import com.railcab.franchise.domain.legal.AddressKind;
import com.railcab.franchise.domain.legal.LegalEntityType;
import com.railcab.franchise.domain.legal.LegalProfile;
import com.railcab.franchise.domain.onboarding.ActivationState;
import com.railcab.franchise.domain.onboarding.Agreement;
import com.railcab.franchise.domain.onboarding.AgreementDraft;
import com.railcab.franchise.domain.onboarding.AgreementRenewal;
import com.railcab.franchise.domain.onboarding.BankAccount;
import com.railcab.franchise.domain.onboarding.BankAccountDraft;
import com.railcab.franchise.domain.onboarding.ChecklistState;
import com.railcab.franchise.domain.onboarding.KycDocument;
import com.railcab.franchise.domain.onboarding.KycDocumentDraft;
import com.railcab.franchise.domain.onboarding.KycDocumentType;
import com.railcab.franchise.domain.onboarding.MoneyAmount;
import com.railcab.franchise.domain.onboarding.OnboardingConstants;
import com.railcab.franchise.domain.onboarding.OnboardingIncompleteException;
import com.railcab.franchise.domain.onboarding.OnboardingStatus;
import com.railcab.franchise.domain.onboarding.OnboardingStore;
import com.railcab.franchise.domain.onboarding.OnboardingValidationException;
import com.railcab.franchise.domain.onboarding.OnboardingView;
import com.railcab.franchise.domain.onboarding.ReviewStatus;
import com.railcab.franchise.domain.onboarding.RoutingType;
import com.railcab.franchise.support.RecordingAudit;

/**
 * The onboarding use case against mocked stores: owner and administrator shapes, owner access, documents, bank account, agreement,
 * optimistic versions, activation and audit.
 */
class FranchiseOnboardingServiceTest {

    private static final String TENANT = "org-a";
    private static final String OWNER = "owner-1";
    private static final String ADMIN = "admin-1";
    private static final String FRANCHISE = "f1";
    private static final Instant NOW = Instant.parse("2026-11-08T10:00:00Z");
    private static final String DMS = "dms-1";

    private final FranchiseStore franchises = mock(FranchiseStore.class);
    private final OnboardingStore store = mock(OnboardingStore.class);
    private final FranchiseLegalProfileUseCase legal = mock(FranchiseLegalProfileUseCase.class);
    private final RecordingAudit audit = new RecordingAudit();
    private FranchiseOnboardingService service;

    @BeforeEach
    void setUp() {
        TransactionTemplate tx = new TransactionTemplate(mock(PlatformTransactionManager.class));
        service = new FranchiseOnboardingService(franchises, store, legal, audit, tx, Clock.fixed(NOW, ZoneOffset.UTC));
        when(franchises.findAnyStatus(TENANT, FRANCHISE)).thenReturn(Optional.of(
                new FranchiseView(FRANCHISE, "RBM-00001", "RBM-00001", OWNER, "ACTIVE", 0, 0, List.of())));
        when(store.activation(TENANT, FRANCHISE)).thenReturn(Optional.of(new ActivationState(OnboardingStatus.ONBOARDING, null, null)));
        when(store.documents(TENANT, FRANCHISE)).thenReturn(List.of());
        when(store.bankAccount(TENANT, FRANCHISE)).thenReturn(Optional.empty());
        when(store.agreement(TENANT, FRANCHISE)).thenReturn(Optional.empty());
        when(legal.get(TENANT, FRANCHISE)).thenReturn(LegalProfile.empty());
    }

    private static KycDocument doc(String id, KycDocumentType type, ReviewStatus status) {
        return new KycDocument(id, type, "ABCDE1234F", DMS, "pan.pdf", "application/pdf", status, null, OWNER, NOW, null, null);
    }

    private static BankAccount bank(ReviewStatus status, long version) {
        return new BankAccount("Acme Pvt Ltd", "IN", "INR", "HDFC Bank", "50100012345678", null, "HDFC0001234", RoutingType.IFSC, DMS,
                "cheque.jpg", status, null, null, null, version, NOW, OWNER);
    }

    private static BankAccountDraft bankDraft(Long version) {
        return new BankAccountDraft("Acme Pvt Ltd", "IN", "INR", "HDFC Bank", "50100012345678", null, "HDFC0001234", DMS, "cheque.jpg", version);
    }

    private static Agreement agreement(long version) {
        return new Agreement("FA-2026-001", LocalDate.parse("2026-11-01"), LocalDate.parse("2026-11-01"), null, AgreementRenewal.NONE, false,
                new MoneyAmount("INR", new BigDecimal("50000.00")), DMS, "agreement.pdf", version, ADMIN, NOW);
    }

    private static AgreementDraft agreementDraft(String signedOn, Long version) {
        return new AgreementDraft("FA-2026-001", signedOn, "2026-11-01", null, "NONE", false, new MoneyAmount("INR", new BigDecimal("50000")),
                DMS, "agreement.pdf", version);
    }

    private static LegalProfile completeProfile() {
        return new LegalProfile(LegalEntityType.PRIVATE_COMPANY, "Acme Pvt Ltd", null, null, "IN", false, List.of(),
                List.of(new LegalProfile.Address(AddressKind.REGISTERED, "1 Road", null, "Pune", "MH", "411001", "IN")), 1L, NOW, OWNER);
    }

    private static void assertConflict(Runnable call, String key) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(FranchiseException.class, e -> {
            assertThat(e.kind()).isEqualTo(FranchiseException.Kind.CONFLICT);
            assertThat(e.getMessage()).isEqualTo(key);
        });
    }

    private static void assertNotFound(Runnable call) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(FranchiseException.class,
                e -> assertThat(e.kind()).isEqualTo(FranchiseException.Kind.NOT_FOUND));
    }

    // ---- reading and shapes ---------------------------------------------------------------------------------------------

    @Test
    void anEmptyOnboardingListsEverythingAsMissing() {
        OnboardingView v = service.get(TENANT, FRANCHISE);

        assertThat(v.franchiseId()).isEqualTo(FRANCHISE);
        assertThat(v.code()).isEqualTo("RBM-00001");
        assertThat(v.onboardingStatus()).isEqualTo(OnboardingStatus.ONBOARDING);
        assertThat(v.checklist().kyc()).isEqualTo(ChecklistState.MISSING);
        assertThat(v.canActivate()).isFalse();
        assertThat(v.missing()).containsExactly("legalProfile", "kyc", "bankAccount", "agreement");
        assertThat(v.bankAccount()).isNull();
        assertThat(v.agreement()).isNull();
    }

    @Test
    void theAdministratorSeesTheFullAccountAndTheOwnerAMaskedOneKycNumbersMaskedForBoth() {
        when(store.bankAccount(TENANT, FRANCHISE)).thenReturn(Optional.of(bank(ReviewStatus.SUBMITTED, 1)));
        when(store.documents(TENANT, FRANCHISE)).thenReturn(List.of(doc("d1", KycDocumentType.IDENTITY_PROOF, ReviewStatus.SUBMITTED)));

        OnboardingView admin = service.get(TENANT, FRANCHISE);
        OnboardingView owner = service.getMine(TENANT, OWNER, FRANCHISE);

        assertThat(admin.bankAccount().accountNumber()).isEqualTo("50100012345678");
        assertThat(owner.bankAccount().accountNumber()).isEqualTo("XXXXXXXXXX5678");
        assertThat(admin.kycDocuments().get(0).number()).isEqualTo("XXXX234F");
        assertThat(owner.kycDocuments().get(0).number()).isEqualTo("XXXX234F");
        assertThat(owner.checklist().bankAccount()).isEqualTo(ChecklistState.SUBMITTED);
    }

    @Test
    void anOwnerReachingAnotherOwnersFranchiseGets404BeforeAnythingIsValidated() {
        assertNotFound(() -> service.getMine(TENANT, "someone-else", FRANCHISE));
        // An invalid draft would be a 400; the franchise check comes first, so it is still a 404.
        assertNotFound(() -> service.submitDocumentMine(TENANT, "someone-else", FRANCHISE, new KycDocumentDraft("BAD", null, null, null, null)));
        assertNotFound(() -> service.saveBankAccountMine(TENANT, "someone-else", FRANCHISE, new BankAccountDraft(null, null, null, null, null,
                null, null, null, null, null)));
        assertNotFound(() -> service.withdrawDocumentMine(TENANT, "someone-else", FRANCHISE, "d1"));
        assertNotFound(() -> service.getMine(TENANT, null, FRANCHISE));
        verify(store, never()).insertDocument(any(), any(), any());
        assertThat(audit.changes).isEmpty();
    }

    @Test
    void aFranchiseOfAnotherOrganizationOrNoIdIsA404() {
        when(franchises.findAnyStatus("org-b", FRANCHISE)).thenReturn(Optional.empty());

        assertNotFound(() -> service.get("org-b", FRANCHISE));
        assertNotFound(() -> service.get(TENANT, " "));
        assertNotFound(() -> service.activate("org-b", ADMIN, FRANCHISE));
    }

    // ---- KYC documents --------------------------------------------------------------------------------------------------

    @Test
    void submittingADocumentStoresItAsSubmittedAndAuditsItMasked() {
        when(store.countDocuments(TENANT, FRANCHISE)).thenReturn(3);

        service.submitDocumentMine(TENANT, OWNER, FRANCHISE, new KycDocumentDraft("identity_proof", "abcde1234f", DMS, "pan.pdf", null));

        verify(franchises).findAnyStatusForUpdate(TENANT, FRANCHISE);
        verify(store).insertDocument(eq(TENANT), eq(FRANCHISE), argThat(d -> d.type() == KycDocumentType.IDENTITY_PROOF
                && "abcde1234f".equals(d.number()) && d.status() == ReviewStatus.SUBMITTED && OWNER.equals(d.submittedBy())
                && NOW.equals(d.submittedAt()) && d.id() != null));
        assertThat(audit.actions()).containsExactly(OnboardingConstants.AUDIT_DOCUMENT_SUBMITTED);
        assertThat(audit.last().subjectType()).isEqualTo(OnboardingConstants.AUDIT_SUBJECT_DOCUMENT);
        assertThat(audit.last().before()).isNull();
        assertThat(((KycDocument) audit.last().after()).number()).isEqualTo("XXXX234f");
    }

    @Test
    void theAdministratorCanSubmitADocumentToo() {
        service.submitDocument(TENANT, ADMIN, FRANCHISE, new KycDocumentDraft("ADDRESS_PROOF", null, DMS, "bill.pdf", null));

        verify(store).insertDocument(eq(TENANT), eq(FRANCHISE), argThat(d -> ADMIN.equals(d.submittedBy())));
    }

    @Test
    void theTwentyFirstDocumentIsRefused() {
        when(store.countDocuments(TENANT, FRANCHISE)).thenReturn(20);

        assertThatThrownBy(() -> service.submitDocument(TENANT, ADMIN, FRANCHISE, new KycDocumentDraft("OTHER", null, DMS, "x.pdf", null)))
                .isInstanceOfSatisfying(OnboardingValidationException.class,
                        e -> assertThat(e.messageKey()).isEqualTo(OnboardingConstants.TOO_MANY_DOCUMENTS));
        verify(store, never()).insertDocument(any(), any(), any());
        assertThat(audit.changes).isEmpty();
    }

    @Test
    void aVerifiedDocumentCannotBeWithdrawn() {
        when(store.document(TENANT, FRANCHISE, "d1")).thenReturn(Optional.of(doc("d1", KycDocumentType.IDENTITY_PROOF, ReviewStatus.VERIFIED)));

        assertConflict(() -> service.withdrawDocumentMine(TENANT, OWNER, FRANCHISE, "d1"), OnboardingConstants.DOCUMENT_VERIFIED);
        verify(store, never()).deleteUnverifiedDocument(any(), any(), any());
        assertThat(audit.changes).isEmpty();
    }

    @Test
    void aDocumentThatTurnedVerifiedMeanwhileIsStillRefused() {
        when(store.document(TENANT, FRANCHISE, "d1")).thenReturn(Optional.of(doc("d1", KycDocumentType.IDENTITY_PROOF, ReviewStatus.SUBMITTED)));
        when(store.deleteUnverifiedDocument(TENANT, FRANCHISE, "d1")).thenReturn(false);

        assertConflict(() -> service.withdrawDocumentMine(TENANT, OWNER, FRANCHISE, "d1"), OnboardingConstants.DOCUMENT_VERIFIED);
    }

    @Test
    void aDocumentOfAnotherFranchiseIsA404() {
        when(store.document(TENANT, FRANCHISE, "other")).thenReturn(Optional.empty());

        assertNotFound(() -> service.withdrawDocumentMine(TENANT, OWNER, FRANCHISE, "other"));
        assertNotFound(() -> service.withdrawDocumentMine(TENANT, OWNER, FRANCHISE, null));
        assertNotFound(() -> service.reviewDocument(TENANT, ADMIN, FRANCHISE, "other", "VERIFY", null));
    }

    @Test
    void withdrawingASubmittedDocumentDeletesItAndAuditsTheBefore() {
        KycDocument d = doc("d1", KycDocumentType.IDENTITY_PROOF, ReviewStatus.REJECTED);
        when(store.document(TENANT, FRANCHISE, "d1")).thenReturn(Optional.of(d));
        when(store.deleteUnverifiedDocument(TENANT, FRANCHISE, "d1")).thenReturn(true);

        service.withdrawDocumentMine(TENANT, OWNER, FRANCHISE, " d1 ");

        assertThat(audit.actions()).containsExactly(OnboardingConstants.AUDIT_DOCUMENT_WITHDRAWN);
        assertThat(((KycDocument) audit.last().before()).number()).isEqualTo("XXXX234F");
        assertThat(audit.last().after()).isNull();
    }

    @Test
    void reviewingADocumentRecordsTheDecisionAndAuditsBeforeAndAfter() {
        KycDocument before = doc("d1", KycDocumentType.IDENTITY_PROOF, ReviewStatus.SUBMITTED);
        KycDocument after = new KycDocument("d1", KycDocumentType.IDENTITY_PROOF, "ABCDE1234F", DMS, "pan.pdf", null, ReviewStatus.REJECTED,
                "Blurred", OWNER, NOW, ADMIN, NOW);
        when(store.document(TENANT, FRANCHISE, "d1")).thenReturn(Optional.of(before), Optional.of(after));
        when(store.reviewDocument(TENANT, FRANCHISE, "d1", ReviewStatus.REJECTED, "Blurred", ADMIN, NOW)).thenReturn(true);

        service.reviewDocument(TENANT, ADMIN, FRANCHISE, "d1", "reject", "Blurred");

        assertThat(audit.actions()).containsExactly(OnboardingConstants.AUDIT_DOCUMENT_REVIEWED);
        assertThat(((KycDocument) audit.last().before()).status()).isEqualTo(ReviewStatus.SUBMITTED);
        assertThat(((KycDocument) audit.last().after()).status()).isEqualTo(ReviewStatus.REJECTED);
    }

    @Test
    void anInvalidReviewIsA400AndNothingChanges() {
        when(store.document(TENANT, FRANCHISE, "d1")).thenReturn(Optional.of(doc("d1", KycDocumentType.IDENTITY_PROOF, ReviewStatus.SUBMITTED)));

        assertThatThrownBy(() -> service.reviewDocument(TENANT, ADMIN, FRANCHISE, "d1", "REJECT", null))
                .isInstanceOf(OnboardingValidationException.class);
        verify(store, never()).reviewDocument(any(), any(), any(), any(), any(), any(), any());
    }

    // ---- bank account ---------------------------------------------------------------------------------------------------

    @Test
    void theFirstBankSaveInsertsAndAuditsAMaskedAccount() {
        when(store.bankAccount(TENANT, FRANCHISE)).thenReturn(Optional.empty(), Optional.of(bank(ReviewStatus.SUBMITTED, 1)));
        when(store.insertBankAccount(eq(TENANT), eq(FRANCHISE), any(), eq(OWNER), eq(NOW))).thenReturn(true);

        OnboardingView v = service.saveBankAccountMine(TENANT, OWNER, FRANCHISE, bankDraft(null));

        assertThat(v.bankAccount().accountNumber()).as("owner shape").isEqualTo("XXXXXXXXXX5678");
        assertThat(audit.actions()).containsExactly(OnboardingConstants.AUDIT_BANK_ACCOUNT_SAVED);
        assertThat(audit.last().before()).isNull();
        assertThat(((BankAccount) audit.last().after()).accountNumber()).isEqualTo("XXXXXXXXXX5678");
    }

    @Test
    void aBankSaveWithTheStoredVersionReplacesItAndTheAdministratorSeesItInFull() {
        when(store.bankAccount(TENANT, FRANCHISE)).thenReturn(Optional.of(bank(ReviewStatus.VERIFIED, 1)),
                Optional.of(bank(ReviewStatus.SUBMITTED, 2)));
        when(store.updateBankAccount(eq(TENANT), eq(FRANCHISE), any(), eq(1L), eq(ADMIN), eq(NOW))).thenReturn(true);

        OnboardingView v = service.saveBankAccount(TENANT, ADMIN, FRANCHISE, bankDraft(1L));

        assertThat(v.bankAccount().accountNumber()).isEqualTo("50100012345678");
        assertThat(((BankAccount) audit.last().before()).status()).isEqualTo(ReviewStatus.VERIFIED);
        assertThat(((BankAccount) audit.last().before()).accountNumber()).isEqualTo("XXXXXXXXXX5678");
        assertThat(((BankAccount) audit.last().after()).version()).isEqualTo(2L);
    }

    @Test
    void aStaleBankSaveIsA409AndNothingIsWritten() {
        when(store.bankAccount(TENANT, FRANCHISE)).thenReturn(Optional.of(bank(ReviewStatus.SUBMITTED, 3)));

        assertConflict(() -> service.saveBankAccount(TENANT, ADMIN, FRANCHISE, bankDraft(2L)), OnboardingConstants.STALE_VERSION);
        assertConflict(() -> service.saveBankAccount(TENANT, ADMIN, FRANCHISE, bankDraft(null)), OnboardingConstants.STALE_VERSION);
        when(store.bankAccount(TENANT, FRANCHISE)).thenReturn(Optional.empty());
        assertConflict(() -> service.saveBankAccount(TENANT, ADMIN, FRANCHISE, bankDraft(1L)), OnboardingConstants.STALE_VERSION);
        verify(store, never()).updateBankAccount(any(), any(), any(), anyLong(), any(), any());
        verify(store, never()).insertBankAccount(any(), any(), any(), any(), any());
        assertThat(audit.changes).isEmpty();
    }

    @Test
    void aBankReviewWithoutAnAccountIsA409() {
        assertConflict(() -> service.reviewBankAccount(TENANT, ADMIN, FRANCHISE, "VERIFY", null), OnboardingConstants.NO_BANK_ACCOUNT);
    }

    @Test
    void aBankReviewRecordsTheDecision() {
        when(store.bankAccount(TENANT, FRANCHISE)).thenReturn(Optional.of(bank(ReviewStatus.SUBMITTED, 1)));
        when(store.reviewBankAccount(TENANT, FRANCHISE, ReviewStatus.VERIFIED, null, ADMIN, NOW)).thenReturn(true);

        service.reviewBankAccount(TENANT, ADMIN, FRANCHISE, "VERIFY", "ignored");

        verify(store).reviewBankAccount(TENANT, FRANCHISE, ReviewStatus.VERIFIED, null, ADMIN, NOW);
        assertThat(audit.actions()).containsExactly(OnboardingConstants.AUDIT_BANK_ACCOUNT_REVIEWED);
    }

    @Test
    void aBankReviewOfAnAccountRemovedMeanwhileIsA409() {
        when(store.bankAccount(TENANT, FRANCHISE)).thenReturn(Optional.of(bank(ReviewStatus.SUBMITTED, 1)));
        when(store.reviewBankAccount(any(), any(), any(), any(), any(), any())).thenReturn(false);

        assertConflict(() -> service.reviewBankAccount(TENANT, ADMIN, FRANCHISE, "VERIFY", null), OnboardingConstants.NO_BANK_ACCOUNT);
    }

    // ---- agreement ------------------------------------------------------------------------------------------------------

    @Test
    void theFirstAgreementIsRecordedAndAudited() {
        when(store.agreement(TENANT, FRANCHISE)).thenReturn(Optional.empty(), Optional.of(agreement(1)));
        when(store.insertAgreement(eq(TENANT), eq(FRANCHISE), any(), eq(ADMIN), eq(NOW))).thenReturn(true);

        OnboardingView v = service.recordAgreement(TENANT, ADMIN, FRANCHISE, agreementDraft("2026-11-08", null));

        verify(store).insertAgreement(eq(TENANT), eq(FRANCHISE), argThat(a -> a.securityDeposit().value().equals(new BigDecimal("50000.00"))),
                eq(ADMIN), eq(NOW));
        assertThat(v.agreement().version()).isEqualTo(1L);
        assertThat(audit.actions()).containsExactly(OnboardingConstants.AUDIT_AGREEMENT_RECORDED);
    }

    @Test
    void reRecordingWithTheStoredVersionReplacesTheAgreement() {
        when(store.agreement(TENANT, FRANCHISE)).thenReturn(Optional.of(agreement(1)), Optional.of(agreement(2)));
        when(store.updateAgreement(eq(TENANT), eq(FRANCHISE), any(), eq(1L), eq(ADMIN), eq(NOW))).thenReturn(true);

        service.recordAgreement(TENANT, ADMIN, FRANCHISE, agreementDraft("2026-11-01", 1L));

        assertThat(((Agreement) audit.last().before()).version()).isEqualTo(1L);
        assertThat(((Agreement) audit.last().after()).version()).isEqualTo(2L);
    }

    @Test
    void aStaleAgreementIsA409AndOneSignedAfterTodayIsA400() {
        when(store.agreement(TENANT, FRANCHISE)).thenReturn(Optional.of(agreement(2)));

        assertConflict(() -> service.recordAgreement(TENANT, ADMIN, FRANCHISE, agreementDraft("2026-11-01", 1L)), OnboardingConstants.STALE_VERSION);
        assertThatThrownBy(() -> service.recordAgreement(TENANT, ADMIN, FRANCHISE, agreementDraft("2026-11-09", 2L)))
                .isInstanceOfSatisfying(OnboardingValidationException.class,
                        e -> assertThat(e.messageKey()).isEqualTo(OnboardingConstants.SIGNED_IN_FUTURE));
        verify(store, never()).updateAgreement(any(), any(), any(), anyLong(), any(), any());
    }

    // ---- activation -----------------------------------------------------------------------------------------------------

    private void completeEverything() {
        when(legal.get(TENANT, FRANCHISE)).thenReturn(completeProfile());
        when(store.documents(TENANT, FRANCHISE)).thenReturn(List.of(doc("d1", KycDocumentType.IDENTITY_PROOF, ReviewStatus.VERIFIED),
                doc("d2", KycDocumentType.ADDRESS_PROOF, ReviewStatus.VERIFIED)));
        when(store.bankAccount(TENANT, FRANCHISE)).thenReturn(Optional.of(bank(ReviewStatus.VERIFIED, 1)));
        when(store.agreement(TENANT, FRANCHISE)).thenReturn(Optional.of(agreement(1)));
    }

    @Test
    void anIncompleteFranchiseIsNotActivatedAndTheMissingItemsAreListed() {
        when(legal.get(TENANT, FRANCHISE)).thenReturn(completeProfile());
        when(store.agreement(TENANT, FRANCHISE)).thenReturn(Optional.of(agreement(1)));

        assertThatThrownBy(() -> service.activate(TENANT, ADMIN, FRANCHISE)).isInstanceOfSatisfying(OnboardingIncompleteException.class, e -> {
            assertThat(e.kind()).isEqualTo(FranchiseException.Kind.CONFLICT);
            assertThat(e.getMessage()).isEqualTo(OnboardingConstants.INCOMPLETE);
            assertThat(e.missing()).containsExactly("kyc", "bankAccount");
        });
        verify(store, never()).activate(any(), any(), any(), any());
        assertThat(audit.changes).isEmpty();
    }

    @Test
    void anActiveFranchiseIsNotActivatedAgain() {
        completeEverything();
        when(store.activation(TENANT, FRANCHISE)).thenReturn(Optional.of(new ActivationState(OnboardingStatus.ONBOARDED, NOW, ADMIN)));

        assertConflict(() -> service.activate(TENANT, ADMIN, FRANCHISE), OnboardingConstants.ALREADY_ACTIVE);
        verify(store, never()).activate(any(), any(), any(), any());
    }

    @Test
    void aCompleteFranchiseIsActivatedAndAudited() {
        completeEverything();
        when(store.activation(TENANT, FRANCHISE)).thenReturn(Optional.of(new ActivationState(OnboardingStatus.ONBOARDING, null, null)),
                Optional.of(new ActivationState(OnboardingStatus.ONBOARDED, NOW, ADMIN)));
        when(store.activate(TENANT, FRANCHISE, ADMIN, NOW)).thenReturn(true);

        OnboardingView v = service.activate(TENANT, ADMIN, FRANCHISE);

        assertThat(v.onboardingStatus()).isEqualTo(OnboardingStatus.ONBOARDED);
        assertThat(v.activatedBy()).isEqualTo(ADMIN);
        assertThat(v.canActivate()).isFalse();
        verify(franchises).findAnyStatusForUpdate(TENANT, FRANCHISE);
        assertThat(audit.actions()).containsExactly(OnboardingConstants.AUDIT_FRANCHISE_ACTIVATED);
        assertThat(((ActivationState) audit.last().before()).status()).isEqualTo(OnboardingStatus.ONBOARDING);
        assertThat(((ActivationState) audit.last().after()).status()).isEqualTo(OnboardingStatus.ONBOARDED);
    }

    @Test
    void anActivationThatLostARaceIsAlreadyActive() {
        completeEverything();
        when(store.activate(TENANT, FRANCHISE, ADMIN, NOW)).thenReturn(false);

        assertConflict(() -> service.activate(TENANT, ADMIN, FRANCHISE), OnboardingConstants.ALREADY_ACTIVE);
        assertThat(audit.changes).isEmpty();
    }

    @Test
    void nothingIsReadForAnUnknownFranchise() {
        when(franchises.findAnyStatus(TENANT, "nope")).thenReturn(Optional.empty());

        assertNotFound(() -> service.recordAgreement(TENANT, ADMIN, "nope", agreementDraft("2026-11-01", null)));
        verifyNoInteractions(legal);
    }
}
