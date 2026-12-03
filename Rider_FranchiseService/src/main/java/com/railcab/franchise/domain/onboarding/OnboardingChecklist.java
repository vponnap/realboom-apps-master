package com.railcab.franchise.domain.onboarding;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import com.railcab.franchise.domain.legal.AddressKind;
import com.railcab.franchise.domain.legal.LegalProfile;

/**
 * What a franchise still needs before it can be activated: its legal profile, its KYC documents, its payout bank account and its
 * agreement. Pure: computed from what is stored, never stored itself.
 */
public record OnboardingChecklist(ChecklistState legalProfile, ChecklistState kyc, ChecklistState bankAccount, ChecklistState agreement) {

    /** The checklist of a franchise from its legal profile (null: none), documents, bank account (null: none) and agreement (null: none). */
    public static OnboardingChecklist of(LegalProfile profile, Collection<KycDocument> documents, BankAccount bankAccount, Agreement agreement) {
        return new OnboardingChecklist(legalProfileState(profile), kycState(documents),
                bankAccount == null ? ChecklistState.MISSING : ChecklistState.valueOf(bankAccount.status().name()),
                agreement == null ? ChecklistState.MISSING : ChecklistState.DONE);
    }

    /** DONE when the profile names the legal entity (name and type) and has a registered address; otherwise MISSING. */
    public static ChecklistState legalProfileState(LegalProfile profile) {
        boolean done = profile != null && profile.legalName() != null && profile.entityType() != null
                && profile.addresses().stream().anyMatch(a -> a.kind() == AddressKind.REGISTERED);
        return done ? ChecklistState.DONE : ChecklistState.MISSING;
    }

    /**
     * VERIFIED when a verified identity proof and a verified address proof exist; else REJECTED when at least one document is
     * rejected and none is waiting for review; else SUBMITTED when any document is waiting; else MISSING.
     */
    public static ChecklistState kycState(Collection<KycDocument> documents) {
        List<KycDocument> all = documents == null ? List.of() : List.copyOf(documents);
        boolean identity = all.stream().anyMatch(d -> d.type() == KycDocumentType.IDENTITY_PROOF && d.status() == ReviewStatus.VERIFIED);
        boolean address = all.stream().anyMatch(d -> d.type() == KycDocumentType.ADDRESS_PROOF && d.status() == ReviewStatus.VERIFIED);
        boolean submitted = all.stream().anyMatch(d -> d.status() == ReviewStatus.SUBMITTED);
        boolean rejected = all.stream().anyMatch(d -> d.status() == ReviewStatus.REJECTED);
        if (identity && address) {
            return ChecklistState.VERIFIED;
        }
        if (rejected && !submitted) {
            return ChecklistState.REJECTED;
        }
        return submitted ? ChecklistState.SUBMITTED : ChecklistState.MISSING;
    }

    /** The checklist keys that are not complete, in the order legalProfile, kyc, bankAccount, agreement. */
    public List<String> missing() {
        List<String> out = new ArrayList<>();
        if (legalProfile != ChecklistState.DONE) {
            out.add(OnboardingConstants.CHECK_LEGAL_PROFILE);
        }
        if (kyc != ChecklistState.VERIFIED) {
            out.add(OnboardingConstants.CHECK_KYC);
        }
        if (bankAccount != ChecklistState.VERIFIED) {
            out.add(OnboardingConstants.CHECK_BANK_ACCOUNT);
        }
        if (agreement != ChecklistState.DONE) {
            out.add(OnboardingConstants.CHECK_AGREEMENT);
        }
        return List.copyOf(out);
    }

    /** True when every item is complete. */
    public boolean complete() {
        return missing().isEmpty();
    }

    /** True when a franchise in {@code status} with this checklist may be activated now. */
    public boolean canActivate(OnboardingStatus status) {
        return status == OnboardingStatus.ONBOARDING && complete();
    }
}
