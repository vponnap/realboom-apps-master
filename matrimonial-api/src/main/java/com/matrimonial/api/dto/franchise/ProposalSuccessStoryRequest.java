package com.matrimonial.api.dto.franchise;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** The success story of a confirmed marriage, with the proof (wedding photo or invitation) already in the document store. */
public record ProposalSuccessStoryRequest(@NotBlank @Size(max = 200) String title, @NotBlank @Size(max = 5000) String story,
                                          @NotBlank @Size(max = 100) String proofDocumentId) {
}
