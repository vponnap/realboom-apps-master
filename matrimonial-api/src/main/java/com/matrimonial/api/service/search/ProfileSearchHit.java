package com.matrimonial.api.service.search;

import java.time.LocalDate;

/** One profile returned by the index: just what a result card shows. */
public record ProfileSearchHit(String profileId, String fullName, String gender, LocalDate dateOfBirth, String city, String state,
                               String community, String diet, String primaryPhotoId) {
}
