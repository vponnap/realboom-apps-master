package com.matrimonial.api.service.search;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.dto.SearchRequest;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

/**
 * Turns a member's search request into index conditions. Two are fixed by the server and never taken from the client: only
 * APPROVED profiles, and only the viewer's opposite gender. An empty box means "no filter", and an age range becomes a
 * date-of-birth window so the index does no age arithmetic.
 */
public final class ProfileSearchClauses {

    private ProfileSearchClauses() {
    }

    public static List<ProfileSearchClause> of(SearchRequest request, DomainEnums.Gender viewerGender, Clock clock) {
        List<ProfileSearchClause> clauses = new ArrayList<>();
        clauses.add(ProfileSearchClause.eq(ProfileSearchFields.REVIEW_STATUS, DomainEnums.ReviewStatus.APPROVED));
        clauses.add(ProfileSearchClause.eq(ProfileSearchFields.GENDER, viewerGender.opposite()));
        text(clauses, ProfileSearchFields.CITY, request.getCity());
        text(clauses, ProfileSearchFields.STATE, request.getState());
        text(clauses, ProfileSearchFields.COUNTRY, request.getCountry());
        text(clauses, ProfileSearchFields.COMMUNITY, request.getCommunity());
        text(clauses, ProfileSearchFields.RELIGION, request.getReligion());
        text(clauses, ProfileSearchFields.EDUCATION, request.getEducation());
        text(clauses, ProfileSearchFields.PROFESSION, request.getProfession());
        if (request.getName() != null && !request.getName().isBlank()) {
            clauses.add(ProfileSearchClause.like(ProfileSearchFields.FULL_NAME, request.getName().trim()));
        }
        if (request.getDiet() != null) {
            clauses.add(ProfileSearchClause.eq(ProfileSearchFields.DIET, request.getDiet().name()));
        }
        if (request.getFamilyType() != null) {
            clauses.add(ProfileSearchClause.eq(ProfileSearchFields.FAMILY_TYPE, request.getFamilyType().name()));
        }
        LocalDate today = LocalDate.now(clock.withZone(ZoneOffset.UTC));
        if (request.getMaxAge() != null) {   // at most N years old: born after today minus (N + 1) years
            clauses.add(ProfileSearchClause.ge(ProfileSearchFields.DATE_OF_BIRTH,
                    ProfileSearchSlots.instant(today.minusYears(request.getMaxAge() + 1L).plusDays(1))));
        }
        if (request.getMinAge() != null) {   // at least N years old: born on or before today minus N years
            clauses.add(ProfileSearchClause.le(ProfileSearchFields.DATE_OF_BIRTH,
                    ProfileSearchSlots.instant(today.minusYears(request.getMinAge()))));
        }
        if (request.getHeightCmMin() != null) {
            clauses.add(ProfileSearchClause.ge(ProfileSearchFields.HEIGHT_CM, request.getHeightCmMin()));
        }
        if (request.getHeightCmMax() != null) {
            clauses.add(ProfileSearchClause.le(ProfileSearchFields.HEIGHT_CM, request.getHeightCmMax()));
        }
        if (request.getMaritalStatus() != null) {
            clauses.add(ProfileSearchClause.eq(ProfileSearchFields.MARITAL_STATUS, request.getMaritalStatus().name()));
        }
        if (request.getMinAnnualIncome() != null) {
            clauses.add(ProfileSearchClause.ge(ProfileSearchFields.ANNUAL_INCOME, request.getMinAnnualIncome().value().toPlainString()));
        }
        if (request.getMaxAnnualIncome() != null) {
            clauses.add(ProfileSearchClause.le(ProfileSearchFields.ANNUAL_INCOME, request.getMaxAnnualIncome().value().toPlainString()));
        }
        return clauses;
    }

    /** True when the request uses a filter only subscribers may use: height, marital status or income. */
    public static boolean usesPremiumFilter(SearchRequest request) {
        return request.getHeightCmMin() != null || request.getHeightCmMax() != null || request.getMaritalStatus() != null
                || request.getMinAnnualIncome() != null || request.getMaxAnnualIncome() != null;
    }

    private static void text(List<ProfileSearchClause> clauses, String field, String value) {
        if (value != null && !value.isBlank()) {
            clauses.add(ProfileSearchClause.eq(field, value.trim()));
        }
    }
}
