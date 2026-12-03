package com.railcab.franchise.adapter.in.web;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.railcab.franchise.domain.onboarding.Agreement;
import com.railcab.franchise.domain.onboarding.BankAccount;
import com.railcab.franchise.domain.onboarding.KycDocument;
import com.railcab.franchise.domain.onboarding.OnboardingChecklist;
import com.railcab.franchise.domain.onboarding.OnboardingView;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * A franchise's onboarding as answered by every onboarding endpoint. Every field is always present (null or empty when nothing is
 * saved yet). Times are ISO-8601 instants, dates ISO-8601 dates. Whether the bank account number is masked depends on the endpoint
 * (owner: masked), which the use case has already decided; KYC numbers are always masked.
 */
@JsonInclude(JsonInclude.Include.ALWAYS)
@Schema(description = "A franchise's onboarding: status, checklist, KYC documents, payout bank account and agreement.")
public record OnboardingResponse(String franchiseId, String code, String onboardingStatus, String activatedAt, String activatedBy,
                                 ChecklistResponse checklist, boolean canActivate, List<String> missing,
                                 List<KycDocumentResponse> kycDocuments, BankAccountResponse bankAccount, AgreementResponse agreement) {

    /** The state of each checklist item. */
    public record ChecklistResponse(String legalProfile, String kyc, String bankAccount, String agreement) {
    }

    /** One KYC document; {@code number} is masked. */
    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record KycDocumentResponse(String id, String type, String number, String dmsDocumentId, String fileName, String contentType,
                                      String status, String rejectReason, String submittedBy, String submittedAt, String reviewedBy,
                                      String reviewedAt) {
    }

    /** The payout bank account. */
    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record BankAccountResponse(String holderName, String country, String currency, String bankName, String accountNumber,
                                      String iban, String routingCode, String routingType, String proofDmsDocumentId,
                                      String proofFileName, String status, String rejectReason, String reviewedBy, String reviewedAt,
                                      Long version, String updatedAt, String updatedBy) {
    }

    /** An amount with its currency. */
    public record AmountResponse(String code, BigDecimal value) {
    }

    /** The franchise agreement. */
    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record AgreementResponse(String agreementNumber, String signedOn, String startsOn, String endsOn, String renewal,
                                    boolean exclusiveTerritory, AmountResponse securityDeposit, String signedCopyDmsDocumentId,
                                    String signedCopyFileName, Long version, String recordedBy, String recordedAt) {
    }

    static OnboardingResponse of(OnboardingView v) {
        OnboardingChecklist c = v.checklist();
        return new OnboardingResponse(v.franchiseId(), v.code(), v.onboardingStatus().name(), text(v.activatedAt()), v.activatedBy(),
                new ChecklistResponse(c.legalProfile().name(), c.kyc().name(), c.bankAccount().name(), c.agreement().name()),
                v.canActivate(), v.missing(), v.kycDocuments().stream().map(OnboardingResponse::document).toList(),
                v.bankAccount() == null ? null : bank(v.bankAccount()), v.agreement() == null ? null : agreement(v.agreement()));
    }

    private static KycDocumentResponse document(KycDocument d) {
        return new KycDocumentResponse(d.id(), d.type().name(), d.number(), d.dmsDocumentId(), d.fileName(), d.contentType(),
                d.status().name(), d.rejectReason(), d.submittedBy(), text(d.submittedAt()), d.reviewedBy(), text(d.reviewedAt()));
    }

    private static BankAccountResponse bank(BankAccount b) {
        return new BankAccountResponse(b.holderName(), b.country(), b.currency(), b.bankName(), b.accountNumber(), b.iban(),
                b.routingCode(), b.routingType() == null ? null : b.routingType().name(), b.proofDmsDocumentId(), b.proofFileName(),
                b.status().name(), b.rejectReason(), b.reviewedBy(), text(b.reviewedAt()), b.version(), text(b.updatedAt()), b.updatedBy());
    }

    private static AgreementResponse agreement(Agreement a) {
        return new AgreementResponse(a.agreementNumber(), date(a.signedOn()), date(a.startsOn()), date(a.endsOn()), a.renewal().name(),
                a.exclusiveTerritory(), a.securityDeposit() == null ? null
                        : new AmountResponse(a.securityDeposit().code(), a.securityDeposit().value()),
                a.signedCopyDmsDocumentId(), a.signedCopyFileName(), a.version(), a.recordedBy(), text(a.recordedAt()));
    }

    private static String text(Instant instant) {
        return instant == null ? null : instant.toString();
    }

    private static String date(LocalDate date) {
        return date == null ? null : date.toString();
    }
}
