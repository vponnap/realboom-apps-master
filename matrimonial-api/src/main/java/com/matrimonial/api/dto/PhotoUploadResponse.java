package com.matrimonial.api.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PhotoUploadResponse {
    private String photoId;

    /** How many other profiles already have a nearly identical picture; set only for staff uploads, null otherwise. */
    private Integer possibleDuplicates;
}
