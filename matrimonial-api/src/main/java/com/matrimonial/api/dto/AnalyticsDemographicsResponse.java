package com.matrimonial.api.dto;

import lombok.Builder;
import lombok.Data;

import java.util.List;

/**
 * Who is actually on the platform, across the dimensions matching cares about. Read as a pair of
 * columns (men vs women) this is a supply/demand map: a city with 400 grooms and 30 brides is a
 * match-quality problem long before anyone complains about it.
 *
 * Computed over APPROVED profiles only - pending and rejected ones aren't visible to members, so
 * counting them would describe a platform that doesn't exist yet.
 */
@Data
@Builder
public class AnalyticsDemographicsResponse {

    private long approvedProfiles;

    private List<Bucket> byGender;
    private List<Bucket> byAgeBand;
    private List<Bucket> byMaritalStatus;
    private List<Bucket> byReligion;
    private List<Bucket> byMotherTongue;
    private List<Bucket> byEducation;
    private List<Bucket> byState;
    /** Top cities only - the long tail is noise on a chart. */
    private List<Bucket> topCities;

    @Data
    @Builder
    public static class Bucket {
        private String key;
        private long total;
        /** Split within the bucket, so each row reads as supply vs demand rather than one lump. */
        private long male;
        private long female;
    }
}
