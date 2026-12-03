package com.matrimonial.api.service.search;



import com.matrimonial.api.util.Money;
import java.math.BigDecimal;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.dto.SearchRequest;
import com.matrimonial.api.dto.SearchResultResponse;
import com.matrimonial.api.exception.PremiumSearchFilterException;
import com.matrimonial.api.exception.SearchUnavailableException;
import com.matrimonial.api.service.payment.ProfileBoostService;
import com.matrimonial.api.service.payment.SubscriptionService;
import com.matrimonial.api.service.profile.ProfileService;
import com.matrimonial.api.service.profile.ProfileVisibilityService;
import com.railcab.resilient.DownstreamUnavailableException;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Member search on the shared index: what is indexed, what is asked, and what comes back to the member. */
class ProfileSearchTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-06-15T10:00:00Z"), ZoneOffset.UTC);
    private final ObjectMapper json = new ObjectMapper();

    // ---- what is indexed ---------------------------------------------------------------------

    @Test
    void aProfileIsMappedIntoItsSlotsAndEmptyFieldsAreLeftOut() {
        Profile profile = Profile.builder().id("p1").userId("u1").fullName("Asha Rao").gender(DomainEnums.Gender.FEMALE)
                .reviewStatus(DomainEnums.ReviewStatus.APPROVED).city("Hyderabad").dateOfBirth(LocalDate.of(1998, 4, 12))
                .heightCm(162).annualIncome(new BigDecimal("900000")).diet(DomainEnums.Diet.VEGETARIAN).photoIds(List.of("ph1", "ph2")).build();

        Map<String, Object> slots = ProfileSearchSlots.of(profile);

        assertThat(slots).containsEntry("ownerKey", "u1").containsEntry("text1", "Asha Rao").containsEntry("text2", "FEMALE")
                .containsEntry("text3", "APPROVED").containsEntry("text4", "Hyderabad").containsEntry("text11", "VEGETARIAN")
                .containsEntry("text14", "ph1").containsEntry("date1", "1998-04-12T00:00:00Z")
                .containsEntry("number1", 162).containsEntry("amount1", new BigDecimal("900000"))
                .doesNotContainKeys("text5", "text7", "text12", "text13");
    }

    // ---- what is asked -----------------------------------------------------------------------

    private static String value(List<ProfileSearchClause> clauses, String field, String operator) {
        return clauses.stream().filter(c -> c.field().equals(field) && c.operator().equals(operator)).map(ProfileSearchClause::value).findFirst().orElse(null);
    }

    @Test
    void theServerAlwaysAsksForApprovedProfilesOfTheOppositeGender() {
        List<ProfileSearchClause> clauses = ProfileSearchClauses.of(new SearchRequest(), DomainEnums.Gender.MALE, CLOCK);

        assertThat(value(clauses, ProfileSearchFields.REVIEW_STATUS, "EQ")).isEqualTo("APPROVED");
        assertThat(value(clauses, ProfileSearchFields.GENDER, "EQ")).isEqualTo("FEMALE");
        assertThat(clauses).hasSize(2);
    }

    @Test
    void filtersBecomeConditionsAndAnAgeRangeBecomesABirthDateWindow() {
        SearchRequest request = new SearchRequest();
        request.setCity(" Pune ");
        request.setName("asha");
        request.setMinAge(25);
        request.setMaxAge(30);
        request.setHeightCmMin(150);
        request.setMaxAnnualIncome(Money.of(new BigDecimal("2000000"), "INR"));

        List<ProfileSearchClause> clauses = ProfileSearchClauses.of(request, DomainEnums.Gender.MALE, CLOCK);

        assertThat(value(clauses, ProfileSearchFields.CITY, "EQ")).isEqualTo("Pune");
        assertThat(value(clauses, ProfileSearchFields.FULL_NAME, "LIKE")).isEqualTo("asha");
        assertThat(value(clauses, ProfileSearchFields.DATE_OF_BIRTH, "LE")).isEqualTo("2001-06-15T00:00:00Z");   // at least 25 today
        assertThat(value(clauses, ProfileSearchFields.DATE_OF_BIRTH, "GE")).isEqualTo("1995-06-16T00:00:00Z");   // not yet 31
        assertThat(value(clauses, ProfileSearchFields.HEIGHT_CM, "GE")).isEqualTo("150");
        assertThat(value(clauses, ProfileSearchFields.ANNUAL_INCOME, "LE")).isEqualTo("2000000");
    }

    @Test
    void blankBoxesMeanNoFilterAndOnlyHeightMaritalStatusAndIncomeArePremium() {
        SearchRequest request = new SearchRequest();
        request.setCity("  ");
        request.setName("");
        assertThat(ProfileSearchClauses.of(request, DomainEnums.Gender.FEMALE, CLOCK)).hasSize(2);
        assertThat(ProfileSearchClauses.usesPremiumFilter(request)).isFalse();

        request.setMaritalStatus(DomainEnums.MaritalStatus.values()[0]);
        assertThat(ProfileSearchClauses.usesPremiumFilter(request)).isTrue();
    }

    // ---- what comes back ---------------------------------------------------------------------

    @Test
    void theSearchServiceAnswersAreParsedWhateverFormTheDateIsIn() throws Exception {
        JsonNode response = json.readTree("""
                {"success":true,"responseObject":{"totalElements":42,"content":[
                  {"modelKey":"p2","text1":"Ravi","text2":"MALE","date1":"1996-01-02T00:00:00Z","text4":"Pune","text14":"ph9"},
                  {"modelKey":"p3","text1":"Kiran","date1":820540800.0}]}}""");

        ProfileSearchClient.Result result = ProfileSearchClient.parse(response);

        assertThat(result.total()).isEqualTo(42);
        assertThat(result.hits()).extracting(ProfileSearchHit::profileId).containsExactly("p2", "p3");
        assertThat(result.hits().get(0).dateOfBirth()).isEqualTo(LocalDate.of(1996, 1, 2));
        assertThat(result.hits().get(0).primaryPhotoId()).isEqualTo("ph9");
        assertThat(result.hits().get(1).dateOfBirth()).isEqualTo(LocalDate.of(1996, 1, 2));
        assertThat(ProfileSearchClient.parse(json.readTree("{\"success\":false}")).hits()).isEmpty();
    }

    @Test
    void theRequestBodyCarriesTheModelAndTheConditions() {
        Map<String, Object> body = ProfileSearchClient.body(List.of(ProfileSearchClause.eq("text4", "Pune")), 1, 20);

        assertThat(body).containsEntry("page", 1).containsEntry("size", 20);
        assertThat(json.valueToTree(body).at("/query/model").asText()).isEqualTo("MATRIMONY_PROFILE");
        assertThat(json.valueToTree(body).at("/query/group/logic").asText()).isEqualTo("AND");
        assertThat(json.valueToTree(body).at("/query/group/conditions/0/operator").asText()).isEqualTo("EQ");
    }

    // ---- the service -------------------------------------------------------------------------

    private final ProfileSearchClient client = mock(ProfileSearchClient.class);
    private final ProfileService profiles = mock(ProfileService.class);
    private final ProfileVisibilityService visibility = mock(ProfileVisibilityService.class);
    private final SubscriptionService subscriptions = mock(SubscriptionService.class);
    private final ProfileBoostService boosts = mock(ProfileBoostService.class);
    private final com.matrimonial.api.repository.ProfileRepository profileRepo = mock(com.matrimonial.api.repository.ProfileRepository.class);
    private final com.matrimonial.api.service.identity.OrganizationVisibility orgScope = mock(com.matrimonial.api.service.identity.OrganizationVisibility.class);
    private final com.matrimonial.api.repository.SearchActivityRepository activity = mock(com.matrimonial.api.repository.SearchActivityRepository.class);
    private final ProfileSearchService service = new ProfileSearchService(client, profiles, visibility, subscriptions, boosts, CLOCK, profileRepo, orgScope, activity);

    private void viewer() {
        when(profiles.findOwnProfileOrThrow("u1")).thenReturn(Profile.builder().id("me").userId("u1").gender(DomainEnums.Gender.MALE).build());
        when(visibility.blockedRelatedProfileIds("me")).thenReturn(Set.of("blocked"));
        when(profileRepo.findById(org.mockito.ArgumentMatchers.anyString())).thenAnswer(inv -> java.util.Optional.of(Profile.builder().id(inv.getArgument(0)).userId("owner").build()));
        when(orgScope.canSee(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.any())).thenReturn(true);
    }

    private static ProfileSearchHit hit(String id) {
        return new ProfileSearchHit(id, "Name " + id, "FEMALE", LocalDate.of(1998, 6, 15), "Pune", "MH", "Telugu", "VEGETARIAN", null);
    }

    @Test
    void ownAndBlockedProfilesAreLeftOutAndBoostedOnesComeFirst() {
        viewer();
        when(client.search(any(), eq(0), eq(3))).thenReturn(new ProfileSearchClient.Result(List.of(hit("me"), hit("a"), hit("blocked"), hit("b")), 40));
        when(boosts.currentlyBoostedProfileIds(any())).thenReturn(Set.of("b"));

        Page<SearchResultResponse> page = service.search("u1", new SearchRequest(), PageRequest.of(0, 3));

        assertThat(page.getContent()).extracting(SearchResultResponse::getProfileId).containsExactly("b", "a");
        assertThat(page.getContent().get(0).getAge()).isEqualTo(28);
        assertThat(page.getTotalElements()).isEqualTo(40);
    }

    @Test
    void premiumFiltersAreRefusedForANonSubscriberBeforeAnyCallIsMade() {
        viewer();
        when(subscriptions.hasPremiumSearchFilters("me")).thenReturn(false);
        SearchRequest request = new SearchRequest();
        request.setHeightCmMin(160);

        assertThatThrownBy(() -> service.search("u1", request, PageRequest.of(0, 20))).isInstanceOf(PremiumSearchFilterException.class);
        verify(client, never()).search(any(), anyInt(), anyInt());
    }

    @Test
    void aSearchWithAPremiumFilterByASubscriberIsNotedForThePlanUsageFigures() {
        viewer();
        when(subscriptions.hasPremiumSearchFilters("me")).thenReturn(true);
        when(client.search(any(), anyInt(), anyInt())).thenReturn(new ProfileSearchClient.Result(java.util.List.of(), 0));
        SearchRequest request = new SearchRequest();
        request.setHeightCmMin(160);

        service.search("u1", request, PageRequest.of(0, 20));

        verify(activity).save(org.mockito.ArgumentMatchers.argThat(a -> "me".equals(a.getProfileId()) && CLOCK.instant().equals(a.getSearchedAt())));
    }

    @Test
    void anOrdinarySearchAndARefusedPremiumSearchAreNotNoted() {
        viewer();
        when(client.search(any(), anyInt(), anyInt())).thenReturn(new ProfileSearchClient.Result(java.util.List.of(), 0));
        service.search("u1", new SearchRequest(), PageRequest.of(0, 20));

        when(subscriptions.hasPremiumSearchFilters("me")).thenReturn(false);
        SearchRequest premium = new SearchRequest();
        premium.setHeightCmMin(160);
        assertThatThrownBy(() -> service.search("u1", premium, PageRequest.of(0, 20))).isInstanceOf(PremiumSearchFilterException.class);

        verify(activity, never()).save(any());
    }

    @Test
    void aFailureToNoteTheSearchNeverFailsTheSearch() {
        viewer();
        when(subscriptions.hasPremiumSearchFilters("me")).thenReturn(true);
        when(client.search(any(), anyInt(), anyInt())).thenReturn(new ProfileSearchClient.Result(java.util.List.of(), 0));
        when(activity.save(any())).thenThrow(new IllegalStateException("db down"));
        SearchRequest request = new SearchRequest();
        request.setHeightCmMin(160);

        assertThat(service.search("u1", request, PageRequest.of(0, 20)).getContent()).isEmpty();
    }

    @Test
    void anOutageOfTheSearchServiceIsReportedNotAnEmptyList() {
        viewer();
        when(client.search(any(), anyInt(), anyInt())).thenThrow(
                new DownstreamUnavailableException("search", DownstreamUnavailableException.Reason.TIMEOUT, new RuntimeException()));

        assertThatThrownBy(() -> service.search("u1", new SearchRequest(), PageRequest.of(0, 20))).isInstanceOf(SearchUnavailableException.class);
    }
}
