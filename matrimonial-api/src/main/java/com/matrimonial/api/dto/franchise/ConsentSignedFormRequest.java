package com.matrimonial.api.dto.franchise;

import com.matrimonial.api.domain.ConsentPurpose;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.Set;

/** The scanned signed form (a document id from the document store) and what it covers. */
public record ConsentSignedFormRequest(@NotBlank @Size(max = 100) String evidenceDocumentId, Set<ConsentPurpose> purposes) {
}
