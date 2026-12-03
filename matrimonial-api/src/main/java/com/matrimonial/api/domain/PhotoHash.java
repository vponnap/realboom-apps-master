package com.matrimonial.api.domain;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * A 64-bit perceptual hash (difference hash) of a profile photo, kept to notice the same picture on two profiles. The hash is split into
 * four 16-bit bands: two hashes at most 3 bits apart always agree on at least one band, so candidates are found by band and then
 * compared exactly.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PhotoHash {
    private String id;
    private String tenantId;
    private String profileId;
    private String photoId;
    private long hash;
    private int band0;
    private int band1;
    private int band2;
    private int band3;
    private Instant createdAt;
}
