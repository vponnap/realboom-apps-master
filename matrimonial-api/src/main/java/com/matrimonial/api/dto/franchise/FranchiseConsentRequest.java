package com.matrimonial.api.dto.franchise;

import com.matrimonial.api.domain.franchise.FranchiseMatrimonyEnums.ConsentMode;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * The customer's consent to be listed and shown to other families, as captured by the agent. A signed form needs the id of
 * the scanned form (a document in the document service).
 */
public record FranchiseConsentRequest(
        @NotNull ConsentMode mode,
        @Size(max = 100) String evidenceDocumentId) {
}
