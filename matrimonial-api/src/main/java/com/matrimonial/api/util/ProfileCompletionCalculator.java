package com.matrimonial.api.util;

import com.matrimonial.api.domain.Profile;

/**
 * Every field on Profile counts equally, including the always-filled required ones (full
 * name, gender, date of birth, marital status) - so a brand-new profile starts at a
 * nonzero baseline (a real head start, not 0%) and every optional field filled in moves
 * the needle, encouraging richer profiles without a separate "required vs optional" model.
 */
public final class ProfileCompletionCalculator {

    private ProfileCompletionCalculator() {
    }

    public static int percentage(Profile profile) {
        int total = 0;
        int filled = 0;

        total++;
        if (isPresent(profile.getFullName())) filled++;
        total++;
        if (profile.getGender() != null) filled++;
        total++;
        if (profile.getDateOfBirth() != null) filled++;
        total++;
        if (profile.getMaritalStatus() != null) filled++;
        total++;
        if (profile.getHeightCm() != null) filled++;
        total++;
        if (isPresent(profile.getCommunity())) filled++;
        total++;
        if (isPresent(profile.getReligion())) filled++;
        total++;
        if (isPresent(profile.getMotherTongue())) filled++;
        total++;
        if (isPresent(profile.getEducation())) filled++;
        total++;
        if (isPresent(profile.getProfession())) filled++;
        total++;
        if (profile.getAnnualIncome() != null) filled++;
        total++;
        if (isPresent(profile.getCountry())) filled++;
        total++;
        if (isPresent(profile.getState())) filled++;
        total++;
        if (isPresent(profile.getCity())) filled++;
        total++;
        if (isPresent(profile.getAboutMe())) filled++;
        total++;
        if (profile.getDiet() != null) filled++;
        total++;
        if (isPresent(profile.getGothram())) filled++;
        total++;
        if (isPresent(profile.getNakshatra())) filled++;
        total++;
        if (profile.getBodyType() != null) filled++;
        total++;
        if (profile.getFamilyType() != null) filled++;
        total++;
        if (profile.getFamilyValues() != null) filled++;
        total++;
        if (profile.getCreatedBy() != null) filled++;
        total++;
        if (profile.getPhotoIds() != null && !profile.getPhotoIds().isEmpty()) filled++;

        return Math.round(filled * 100f / total);
    }

    private static boolean isPresent(String value) {
        return value != null && !value.isBlank();
    }
}
