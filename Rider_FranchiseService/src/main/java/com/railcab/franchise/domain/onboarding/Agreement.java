package com.railcab.franchise.domain.onboarding;

import java.time.Instant;
import java.time.LocalDate;

/**
 * The franchise agreement as recorded by an administrator (one per franchise; recording again replaces it). The signed copy lives
 * in the document service. {@code securityDeposit} is null when none was agreed; {@code version}, {@code recordedBy} and
 * {@code recordedAt} are null until it is saved.
 */
public record Agreement(String agreementNumber, LocalDate signedOn, LocalDate startsOn, LocalDate endsOn, AgreementRenewal renewal,
                        boolean exclusiveTerritory, MoneyAmount securityDeposit, String signedCopyDmsDocumentId,
                        String signedCopyFileName, Long version, String recordedBy, Instant recordedAt) {
}
