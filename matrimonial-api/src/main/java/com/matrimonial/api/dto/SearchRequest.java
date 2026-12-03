package com.matrimonial.api.dto;



import com.matrimonial.api.util.Money;
import com.matrimonial.api.domain.DomainEnums;
import lombok.Data;

@Data
public class SearchRequest {

    /**
     * Case-insensitive partial match on the profile's full name - for looking up someone
     * already known by name rather than browsing by criteria. Deliberately NOT a premium
     * filter: finding a specific person you were told about is a basic expectation, and the
     * results are the same APPROVED profiles search already returns.
     */
    private String name;

    // No gender filter: SearchService always searches the viewer's opposite gender
    // (see the comment there). A knob a client can set but the server ignores is worse
    // than no knob, so it isn't accepted at all - an unknown query param binds to nothing
    // and is silently dropped, so an older client still sending one is unaffected.
    private Integer minAge;
    private Integer maxAge;
    private String city;
    private String state;
    private String country;
    private String community;
    private String religion;
    private String education;
    private String profession;
    private DomainEnums.Diet diet;
    private DomainEnums.FamilyType familyType;

    /** Premium filters - require an active subscription, see SearchService.search. */
    private Integer heightCmMin;
    private Integer heightCmMax;
    private DomainEnums.MaritalStatus maritalStatus;
    private Money minAnnualIncome;
    private Money maxAnnualIncome;
}
