package com.matrimonial.api.service.search;

import com.matrimonial.api.domain.Profile;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;

/** Pure mapping of a profile into the slot map Rider_SearchAPI indexes. Null fields are left out. */
public final class ProfileSearchSlots {

    private ProfileSearchSlots() {
    }

    public static Map<String, Object> of(Profile profile) {
        Map<String, Object> slots = new LinkedHashMap<>();
        put(slots, ProfileSearchFields.OWNER_KEY, profile.getUserId());
        put(slots, ProfileSearchFields.FULL_NAME, profile.getFullName());
        put(slots, ProfileSearchFields.GENDER, profile.getGender());
        put(slots, ProfileSearchFields.REVIEW_STATUS, profile.getReviewStatus());
        put(slots, ProfileSearchFields.CITY, profile.getCity());
        put(slots, ProfileSearchFields.STATE, profile.getState());
        put(slots, ProfileSearchFields.COUNTRY, profile.getCountry());
        put(slots, ProfileSearchFields.COMMUNITY, profile.getCommunity());
        put(slots, ProfileSearchFields.RELIGION, profile.getReligion());
        put(slots, ProfileSearchFields.EDUCATION, profile.getEducation());
        put(slots, ProfileSearchFields.PROFESSION, profile.getProfession());
        put(slots, ProfileSearchFields.DIET, profile.getDiet());
        put(slots, ProfileSearchFields.FAMILY_TYPE, profile.getFamilyType());
        put(slots, ProfileSearchFields.MARITAL_STATUS, profile.getMaritalStatus());
        if (profile.getPhotoIds() != null && !profile.getPhotoIds().isEmpty()) {
            put(slots, ProfileSearchFields.PRIMARY_PHOTO_ID, profile.getPhotoIds().get(0));
        }
        if (profile.getDateOfBirth() != null) {
            slots.put(ProfileSearchFields.DATE_OF_BIRTH, instant(profile.getDateOfBirth()));
        }
        put(slots, ProfileSearchFields.HEIGHT_CM, profile.getHeightCm());
        put(slots, ProfileSearchFields.ANNUAL_INCOME, profile.getAnnualIncome());
        return slots;
    }

    /** A date as the ISO instant at the start of that day (UTC), the form Rider_SearchAPI stores and compares. */
    public static String instant(LocalDate date) {
        return date.atStartOfDay(ZoneOffset.UTC).toInstant().toString();
    }

    private static void put(Map<String, Object> slots, String key, Object value) {
        if (value != null) {
            slots.put(key, value instanceof Enum<?> e ? e.name() : value);
        }
    }
}
