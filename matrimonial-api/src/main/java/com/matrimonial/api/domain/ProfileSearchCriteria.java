package com.matrimonial.api.domain;


import java.math.BigDecimal;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

/**
 * Plain search criteria passed to ProfileRepository.search(...). Age-range filters
 * are pre-resolved to a date-of-birth window here so repository implementations
 * only translate a straightforward range query, with no age arithmetic duplicated
 * per backend.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProfileSearchCriteria {
    private String excludeProfileId;

    /**
     * Case-insensitive substring match on fullName - unlike every other field here
     * (exact match), this is a genuine contains-search. Ops-only (RM Cases "assign to
     * me" lookup); never populated from the customer-facing SearchRequest.
     */
    private String fullNameContains;

    private DomainEnums.Gender gender;
    private LocalDate dateOfBirthFrom;
    private LocalDate dateOfBirthTo;
    private String city;
    private String state;
    private String country;
    private String community;
    private String religion;
    private String education;
    private String profession;
    private DomainEnums.Diet diet;
    private DomainEnums.FamilyType familyType;
    private DomainEnums.ReviewStatus reviewStatus;

    /** Premium filters - SearchService only populates these for an active subscriber, see SearchService.search. */
    private Integer heightCmMin;
    private Integer heightCmMax;
    private DomainEnums.MaritalStatus maritalStatus;
    private BigDecimal minAnnualIncome;
    private BigDecimal maxAnnualIncome;
}
