package com.railcab.franchise.adapter.in.web;

import java.math.BigDecimal;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.railcab.franchise.domain.onboarding.AgreementDraft;
import com.railcab.franchise.domain.onboarding.BankAccountDraft;
import com.railcab.franchise.domain.onboarding.KycDocumentDraft;
import com.railcab.franchise.domain.onboarding.MoneyAmount;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Payloads of the franchise onboarding endpoints. The rules are checked by the domain after normalisation (so a broken one names its
 * field with a translatable key), so they are not repeated here. Read-only fields of a record sent back as read are ignored.
 */
public final class OnboardingRequests {

    private OnboardingRequests() {
    }

    /** A KYC document already uploaded to the document service. */
    @Schema(description = "A KYC document to add; the file is uploaded to the document service first.")
    public record KycDocumentRequest(
            @Schema(example = "IDENTITY_PROOF") String type,
            @Schema(example = "ABCDE1234F") String number,
            @Schema(description = "Id of the uploaded file in the document service") String dmsDocumentId,
            @Schema(example = "pan.pdf") String fileName,
            @Schema(example = "application/pdf") String contentType) {

        KycDocumentDraft toDraft() {
            return new KycDocumentDraft(type, number, dmsDocumentId, fileName, contentType);
        }
    }

    /** An administrator's decision on a KYC document or the bank account. */
    @Schema(description = "VERIFY or REJECT; a reason is required to reject.")
    public record ReviewRequest(@Schema(example = "REJECT") String decision, @Schema(example = "The copy is not readable") String reason) {
    }

    /** The payout bank account; the routing type is derived from the country, never sent. */
    @JsonIgnoreProperties({"routingType", "status", "rejectReason", "reviewedBy", "reviewedAt", "updatedAt", "updatedBy"})
    @Schema(description = "The account the franchise is paid out to.")
    public record BankAccountRequest(
            @Schema(example = "Acme Pvt Ltd") String holderName,
            @Schema(description = "ISO 3166 alpha-2", example = "IN") String country,
            @Schema(description = "ISO 4217", example = "INR") String currency,
            @Schema(example = "HDFC Bank") String bankName,
            @Schema(example = "50100012345678") String accountNumber,
            @Schema(example = "AE070331234567890123456") String iban,
            @Schema(description = "IFSC (IN), ABA (US), sort code (GB) or SWIFT/BIC (others)", example = "HDFC0001234") String routingCode,
            @Schema(description = "Id of the cancelled cheque or bank letter in the document service") String proofDmsDocumentId,
            @Schema(example = "cheque.jpg") String proofFileName,
            @Schema(description = "The version read; null for the first save.") Long version) {

        BankAccountDraft toDraft() {
            return new BankAccountDraft(holderName, country, currency, bankName, accountNumber, iban, routingCode, proofDmsDocumentId,
                    proofFileName, version);
        }
    }

    /** An amount with its currency. */
    @Schema(description = "An amount with its ISO 4217 currency.")
    public record AmountRequest(@Schema(example = "INR") String code, @Schema(example = "50000.00") BigDecimal value) {
    }

    /** The franchise agreement; recording again replaces it. */
    @JsonIgnoreProperties({"recordedBy", "recordedAt"})
    @Schema(description = "The franchise agreement as signed.")
    public record AgreementRequest(
            @Schema(example = "FA-2026-001") String agreementNumber,
            @Schema(description = "ISO date, not after today", example = "2026-11-01") String signedOn,
            @Schema(example = "2026-11-01") String startsOn,
            @Schema(description = "Optional; not before startsOn", example = "2029-10-31") String endsOn,
            @Schema(example = "BY_NOTICE") String renewal,
            Boolean exclusiveTerritory,
            AmountRequest securityDeposit,
            @Schema(description = "Id of the signed copy in the document service") String signedCopyDmsDocumentId,
            @Schema(example = "agreement.pdf") String signedCopyFileName,
            @Schema(description = "The version read; null for the first recording.") Long version) {

        AgreementDraft toDraft() {
            return new AgreementDraft(agreementNumber, signedOn, startsOn, endsOn, renewal, exclusiveTerritory,
                    securityDeposit == null ? null : new MoneyAmount(securityDeposit.code(), securityDeposit.value()),
                    signedCopyDmsDocumentId, signedCopyFileName, version);
        }
    }
}
