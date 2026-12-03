package com.railcab.franchise.application;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.FranchiseModels.FranchiseView;
import com.railcab.franchise.domain.FranchiseStore;
import com.railcab.franchise.domain.audit.AuditRecorder;
import com.railcab.franchise.domain.onboarding.ActivationState;
import com.railcab.franchise.domain.onboarding.Agreement;
import com.railcab.franchise.domain.onboarding.AgreementDraft;
import com.railcab.franchise.domain.onboarding.BankAccount;
import com.railcab.franchise.domain.onboarding.BankAccountDraft;
import com.railcab.franchise.domain.onboarding.KycDocument;
import com.railcab.franchise.domain.onboarding.KycDocumentDraft;
import com.railcab.franchise.domain.onboarding.OnboardingChecklist;
import com.railcab.franchise.domain.onboarding.OnboardingConstants;
import com.railcab.franchise.domain.onboarding.OnboardingIncompleteException;
import com.railcab.franchise.domain.onboarding.OnboardingRules;
import com.railcab.franchise.domain.onboarding.OnboardingStatus;
import com.railcab.franchise.domain.onboarding.OnboardingStore;
import com.railcab.franchise.domain.onboarding.OnboardingView;
import com.railcab.franchise.domain.onboarding.Review;
import com.railcab.franchise.domain.onboarding.ReviewStatus;

/**
 * Keeps franchises' onboarding: KYC documents, the payout bank account, the agreement and activation. The legal profile item of the
 * checklist is read through {@link FranchiseLegalProfileUseCase}, never from its tables. Saves of the bank account and the agreement
 * are optimistic (the version the caller read must still be the stored one). Every change is audited once committed, with the full
 * account number, IBAN and document numbers masked.
 */
@Service
public class FranchiseOnboardingService implements FranchiseOnboardingUseCase {

    private final FranchiseStore franchises;
    private final OnboardingStore store;
    private final FranchiseLegalProfileUseCase legalProfiles;
    private final AuditRecorder audit;
    private final TransactionTemplate transaction;
    private final Clock clock;

    public FranchiseOnboardingService(FranchiseStore franchises, OnboardingStore store, FranchiseLegalProfileUseCase legalProfiles,
                                      AuditRecorder audit, TransactionTemplate transaction, Clock clock) {
        this.franchises = franchises;
        this.store = store;
        this.legalProfiles = legalProfiles;
        this.audit = audit;
        this.transaction = transaction;
        this.clock = clock;
    }

    // ---- reading --------------------------------------------------------------------------------------------------------

    @Override
    public OnboardingView get(String tenantId, String franchiseId) {
        return view(tenantId, requireFranchise(tenantId, franchiseId));
    }

    @Override
    public OnboardingView getMine(String tenantId, String callerUserId, String franchiseId) {
        return view(tenantId, requireOwned(tenantId, callerUserId, franchiseId)).forOwner();
    }

    // ---- KYC documents --------------------------------------------------------------------------------------------------

    @Override
    public OnboardingView submitDocument(String tenantId, String actorUserId, String franchiseId, KycDocumentDraft draft) {
        FranchiseView franchise = requireFranchise(tenantId, franchiseId);
        addDocument(tenantId, actorUserId, franchise.unitId(), draft);
        return view(tenantId, franchise);
    }

    @Override
    public OnboardingView submitDocumentMine(String tenantId, String callerUserId, String franchiseId, KycDocumentDraft draft) {
        FranchiseView franchise = requireOwned(tenantId, callerUserId, franchiseId);
        addDocument(tenantId, callerUserId, franchise.unitId(), draft);
        return view(tenantId, franchise).forOwner();
    }

    private void addDocument(String tenantId, String actorUserId, String franchiseId, KycDocumentDraft draft) {
        KycDocument document = OnboardingRules.document(draft, UUID.randomUUID().toString(), actorUserId, clock.instant());
        transaction.executeWithoutResult(tx -> {
            // The franchise row is locked so two parallel uploads cannot both take the last free slot.
            franchises.findAnyStatusForUpdate(tenantId, franchiseId);
            OnboardingRules.requireRoomForDocument(store.countDocuments(tenantId, franchiseId));
            store.insertDocument(tenantId, franchiseId, document);
        });
        record(tenantId, actorUserId, OnboardingConstants.AUDIT_DOCUMENT_SUBMITTED, OnboardingConstants.AUDIT_SUBJECT_DOCUMENT,
                document.id(), null, document.masked());
    }

    @Override
    public OnboardingView withdrawDocumentMine(String tenantId, String callerUserId, String franchiseId, String documentId) {
        FranchiseView franchise = requireOwned(tenantId, callerUserId, franchiseId);
        KycDocument document = requireDocument(tenantId, franchise.unitId(), documentId);
        if (document.status() == ReviewStatus.VERIFIED || !store.deleteUnverifiedDocument(tenantId, franchise.unitId(), document.id())) {
            throw FranchiseException.conflict(OnboardingConstants.DOCUMENT_VERIFIED);
        }
        record(tenantId, callerUserId, OnboardingConstants.AUDIT_DOCUMENT_WITHDRAWN, OnboardingConstants.AUDIT_SUBJECT_DOCUMENT,
                document.id(), document.masked(), null);
        return view(tenantId, franchise).forOwner();
    }

    @Override
    public OnboardingView reviewDocument(String tenantId, String actorUserId, String franchiseId, String documentId, String decision,
                                         String reason) {
        FranchiseView franchise = requireFranchise(tenantId, franchiseId);
        KycDocument before = requireDocument(tenantId, franchise.unitId(), documentId);
        Review review = OnboardingRules.review(decision, reason);
        if (!store.reviewDocument(tenantId, franchise.unitId(), before.id(), review.result(), review.reason(), actorUserId, clock.instant())) {
            throw FranchiseException.notFound(OnboardingConstants.DOCUMENT_NOT_FOUND + documentId);
        }
        KycDocument after = store.document(tenantId, franchise.unitId(), before.id()).orElse(before);
        record(tenantId, actorUserId, OnboardingConstants.AUDIT_DOCUMENT_REVIEWED, OnboardingConstants.AUDIT_SUBJECT_DOCUMENT,
                before.id(), before.masked(), after.masked());
        return view(tenantId, franchise);
    }

    // ---- bank account ---------------------------------------------------------------------------------------------------

    @Override
    public OnboardingView saveBankAccount(String tenantId, String actorUserId, String franchiseId, BankAccountDraft draft) {
        FranchiseView franchise = requireFranchise(tenantId, franchiseId);
        writeBankAccount(tenantId, actorUserId, franchise.unitId(), draft);
        return view(tenantId, franchise);
    }

    @Override
    public OnboardingView saveBankAccountMine(String tenantId, String callerUserId, String franchiseId, BankAccountDraft draft) {
        FranchiseView franchise = requireOwned(tenantId, callerUserId, franchiseId);
        writeBankAccount(tenantId, callerUserId, franchise.unitId(), draft);
        return view(tenantId, franchise).forOwner();
    }

    private void writeBankAccount(String tenantId, String actorUserId, String franchiseId, BankAccountDraft draft) {
        BankAccount wanted = OnboardingRules.bankAccount(draft);
        Long expected = draft == null ? null : draft.version();
        Instant now = clock.instant();
        BankAccount[] before = new BankAccount[1];
        BankAccount saved = transaction.execute(tx -> {
            Optional<BankAccount> current = store.bankAccount(tenantId, franchiseId);
            before[0] = current.orElse(null);
            boolean written = expected == null
                    ? current.isEmpty() && store.insertBankAccount(tenantId, franchiseId, wanted, actorUserId, now)
                    : current.isPresent() && expected.equals(current.get().version())
                            && store.updateBankAccount(tenantId, franchiseId, wanted, expected, actorUserId, now);
            if (!written) {
                throw FranchiseException.conflict(OnboardingConstants.STALE_VERSION);
            }
            return store.bankAccount(tenantId, franchiseId).orElse(wanted);
        });
        record(tenantId, actorUserId, OnboardingConstants.AUDIT_BANK_ACCOUNT_SAVED, OnboardingConstants.AUDIT_SUBJECT_BANK_ACCOUNT,
                franchiseId, before[0] == null ? null : before[0].masked(), saved.masked());
    }

    @Override
    public OnboardingView reviewBankAccount(String tenantId, String actorUserId, String franchiseId, String decision, String reason) {
        FranchiseView franchise = requireFranchise(tenantId, franchiseId);
        BankAccount before = store.bankAccount(tenantId, franchise.unitId())
                .orElseThrow(() -> FranchiseException.conflict(OnboardingConstants.NO_BANK_ACCOUNT));
        Review review = OnboardingRules.review(decision, reason);
        if (!store.reviewBankAccount(tenantId, franchise.unitId(), review.result(), review.reason(), actorUserId, clock.instant())) {
            throw FranchiseException.conflict(OnboardingConstants.NO_BANK_ACCOUNT);
        }
        BankAccount after = store.bankAccount(tenantId, franchise.unitId()).orElse(before);
        record(tenantId, actorUserId, OnboardingConstants.AUDIT_BANK_ACCOUNT_REVIEWED, OnboardingConstants.AUDIT_SUBJECT_BANK_ACCOUNT,
                franchise.unitId(), before.masked(), after.masked());
        return view(tenantId, franchise);
    }

    // ---- agreement ------------------------------------------------------------------------------------------------------

    @Override
    public OnboardingView recordAgreement(String tenantId, String actorUserId, String franchiseId, AgreementDraft draft) {
        FranchiseView franchise = requireFranchise(tenantId, franchiseId);
        String id = franchise.unitId();
        Agreement wanted = OnboardingRules.agreement(draft, LocalDate.now(clock));
        Long expected = draft == null ? null : draft.version();
        Instant now = clock.instant();
        Agreement[] before = new Agreement[1];
        Agreement saved = transaction.execute(tx -> {
            Optional<Agreement> current = store.agreement(tenantId, id);
            before[0] = current.orElse(null);
            boolean written = expected == null
                    ? current.isEmpty() && store.insertAgreement(tenantId, id, wanted, actorUserId, now)
                    : current.isPresent() && expected.equals(current.get().version())
                            && store.updateAgreement(tenantId, id, wanted, expected, actorUserId, now);
            if (!written) {
                throw FranchiseException.conflict(OnboardingConstants.STALE_VERSION);
            }
            return store.agreement(tenantId, id).orElse(wanted);
        });
        record(tenantId, actorUserId, OnboardingConstants.AUDIT_AGREEMENT_RECORDED, OnboardingConstants.AUDIT_SUBJECT_AGREEMENT, id,
                before[0], saved);
        return view(tenantId, franchise);
    }

    // ---- activation -----------------------------------------------------------------------------------------------------

    @Override
    public OnboardingView activate(String tenantId, String actorUserId, String franchiseId) {
        FranchiseView franchise = requireFranchise(tenantId, franchiseId);
        String id = franchise.unitId();
        Instant now = clock.instant();
        ActivationState before = transaction.execute(tx -> {
            // Locked, so two parallel activations cannot both pass the checks.
            franchises.findAnyStatusForUpdate(tenantId, id);
            OnboardingView current = view(tenantId, franchise);
            if (current.onboardingStatus() == OnboardingStatus.ONBOARDED) {
                throw FranchiseException.conflict(OnboardingConstants.ALREADY_ACTIVE);
            }
            if (!current.canActivate()) {
                throw new OnboardingIncompleteException(current.missing());
            }
            if (!store.activate(tenantId, id, actorUserId, now)) {
                throw FranchiseException.conflict(OnboardingConstants.ALREADY_ACTIVE);
            }
            return new ActivationState(current.onboardingStatus(), current.activatedAt(), current.activatedBy());
        });
        OnboardingView activated = view(tenantId, franchise);
        record(tenantId, actorUserId, OnboardingConstants.AUDIT_FRANCHISE_ACTIVATED, OnboardingConstants.AUDIT_SUBJECT_FRANCHISE, id,
                before, new ActivationState(activated.onboardingStatus(), activated.activatedAt(), activated.activatedBy()));
        return activated;
    }

    // ---- helpers --------------------------------------------------------------------------------------------------------

    /** The administrator's read model of the franchise, from what is stored now. */
    private OnboardingView view(String tenantId, FranchiseView franchise) {
        String id = franchise.unitId();
        ActivationState activation = store.activation(tenantId, id)
                .orElseThrow(() -> FranchiseException.notFound(OnboardingConstants.FRANCHISE_NOT_FOUND + id));
        List<KycDocument> documents = store.documents(tenantId, id);
        BankAccount bankAccount = store.bankAccount(tenantId, id).orElse(null);
        Agreement agreement = store.agreement(tenantId, id).orElse(null);
        OnboardingChecklist checklist = OnboardingChecklist.of(legalProfiles.get(tenantId, id), documents, bankAccount, agreement);
        return OnboardingView.of(id, franchise.code(), activation, checklist, documents, bankAccount, agreement);
    }

    private KycDocument requireDocument(String tenantId, String franchiseId, String documentId) {
        if (documentId == null || documentId.isBlank()) {
            throw FranchiseException.notFound(OnboardingConstants.DOCUMENT_NOT_FOUND + documentId);
        }
        return store.document(tenantId, franchiseId, documentId.trim())
                .orElseThrow(() -> FranchiseException.notFound(OnboardingConstants.DOCUMENT_NOT_FOUND + documentId));
    }

    private void record(String tenantId, String actorUserId, String action, String subjectType, String subjectId, Object before, Object after) {
        audit.record(new AuditRecorder.Change(tenantId, actorUserId, action, subjectType, subjectId, before, after));
    }

    /** Any franchise of the organization, whatever its status; one that does not exist (or is another organization's) is a 404. */
    private FranchiseView requireFranchise(String tenantId, String franchiseId) {
        if (franchiseId == null || franchiseId.isBlank()) {
            throw FranchiseException.notFound(OnboardingConstants.FRANCHISE_NOT_FOUND + franchiseId);
        }
        return franchises.findAnyStatus(tenantId, franchiseId.trim())
                .orElseThrow(() -> FranchiseException.notFound(OnboardingConstants.FRANCHISE_NOT_FOUND + franchiseId));
    }

    /** The franchise, only when the caller owns it; a missing one and someone else's are answered alike. */
    private FranchiseView requireOwned(String tenantId, String callerUserId, String franchiseId) {
        FranchiseView franchise = requireFranchise(tenantId, franchiseId);
        if (callerUserId == null || !callerUserId.equals(franchise.ownerUserId())) {
            throw FranchiseException.notFound(OnboardingConstants.FRANCHISE_NOT_FOUND + franchiseId);
        }
        return franchise;
    }
}
