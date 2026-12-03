package com.railcab.franchise.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.franchise.application.CommissionPlanUseCase;
import com.railcab.franchise.application.FeeScheduleUseCase;
import com.railcab.franchise.application.PayoutRuleUseCase;
import com.railcab.franchise.application.ReferralPlanUseCase;
import com.railcab.franchise.application.RuleResolveUseCase;
import com.railcab.franchise.common.CommonRequestMapper;
import com.railcab.franchise.common.GlobalExceptionHandler;
import com.railcab.franchise.config.security.CallerDetails;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.commission.CashbackCondition;
import com.railcab.franchise.domain.commission.CommissionParty;
import com.railcab.franchise.domain.commission.CommissionPlan;
import com.railcab.franchise.domain.commission.CommissionPlan.PlanLine;
import com.railcab.franchise.domain.commission.CommissionPlanStore;
import com.railcab.franchise.domain.commission.ReferralRate;
import com.railcab.franchise.domain.fee.FeeSchedule;
import com.railcab.franchise.domain.fee.FeeTerms;
import com.railcab.franchise.domain.fee.FeeValueType;
import com.railcab.franchise.domain.fee.GstTreatment;
import com.railcab.franchise.domain.payout.PayoutRule;
import com.railcab.franchise.domain.referral.ReferralPlan;
import com.railcab.franchise.domain.commission.PlaceKey;
import com.railcab.franchise.domain.commission.PlaceTypeTierMode;
import com.railcab.franchise.domain.location.LocationType;
import com.railcab.franchise.domain.rule.RuleScope;
import com.railcab.franchise.domain.rule.ScopeFilter;
import com.railcab.franchise.domain.rule.ScopeLevel;

import jakarta.validation.Validation;

/** The money-rule endpoints: organization and caller come from the token, bodies are validated and mapped, failures use the standard envelope. */
class MoneyRuleControllerTest {
    private static final String TENANT = "org-a";
    private static final String USER = "admin-1";
    private static final String BASE = "/api/v1/franchise";

    private final FeeScheduleUseCase fees = mock(FeeScheduleUseCase.class);
    private final CommissionPlanUseCase plans = mock(CommissionPlanUseCase.class);
    private final ReferralPlanUseCase referrals = mock(ReferralPlanUseCase.class);
    private final PayoutRuleUseCase payoutRules = mock(PayoutRuleUseCase.class);
    private final RuleResolveUseCase resolver = mock(RuleResolveUseCase.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        var auth = new UsernamePasswordAuthenticationToken(USER, null, List.of());
        auth.setDetails(new CallerDetails(TENANT, false));
        SecurityContextHolder.getContext().setAuthentication(auth);
        CommonRequestMapper mapper = new CommonRequestMapper(new ObjectMapper(), Validation.buildDefaultValidatorFactory().getValidator());
        mvc = MockMvcBuilders.standaloneSetup(new MoneyRuleController(fees, plans, referrals, payoutRules, resolver, mapper))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private static FeeSchedule feeRow() {
        return new FeeSchedule("fee-1", TENANT, RuleScope.ofCity("BLR", "RIDE"),
                new FeeTerms(FeeValueType.FIXED, new BigDecimal("100000"), null, null, null, null, GstTreatment.INCLUSIVE, 1800), "INR", 20, null, 1,
                LocalDate.parse("2026-01-01"), null, 0);
    }

    private static final String FEE_BODY = """
            {"requestObject":{"scopeLevel":"city_vertical","cityCode":"blr","vertical":"ride","effectiveFrom":"2026-01-01",
            "terms":{"feeType":"fixed","fixedAmount":100000,"gstTreatment":"inclusive"},"maxAgents":20}}""";

    @Test
    void aFeeRowIsCreatedFromTheBodyWithTheTenantAndActorFromTheTokenAndAnswers201() throws Exception {
        when(fees.create(eq(TENANT), eq(USER), any())).thenReturn(feeRow());

        mvc.perform(post(BASE + "/fee-schedules").contentType(MediaType.APPLICATION_JSON).content(FEE_BODY)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true)).andExpect(jsonPath("$.responseObject.id").value("fee-1"))
                .andExpect(jsonPath("$.responseObject.scope.level").value("CITY_VERTICAL")).andExpect(jsonPath("$.responseObject.terms.gstRateBp").value(1800))
                .andExpect(jsonPath("$.responseObject.scheduleVersion").value(1)).andExpect(jsonPath("$.responseObject.version").value(0));

        ArgumentCaptor<FeeScheduleUseCase.Command> command = ArgumentCaptor.forClass(FeeScheduleUseCase.Command.class);
        verify(fees).create(eq(TENANT), eq(USER), command.capture());
        assertThat(command.getValue().scope()).isEqualTo(RuleScope.ofCity("BLR", "RIDE"));
        assertThat(command.getValue().terms().feeType()).isEqualTo(FeeValueType.FIXED);
        assertThat(command.getValue().terms().gstTreatment()).isEqualTo(GstTreatment.INCLUSIVE);
        assertThat(command.getValue().terms().gstRateBp()).isNull();
        assertThat(command.getValue().effectiveFrom()).isEqualTo(LocalDate.parse("2026-01-01"));
        assertThat(command.getValue().effectiveTo()).isNull();
    }

    @Test
    void aTenantInTheBodyIsRefusedBecauseTheOrganizationIsTheTokensOnly() throws Exception {
        mvc.perform(post(BASE + "/fee-schedules").contentType(MediaType.APPLICATION_JSON).content(FEE_BODY.replace("\"maxAgents\":20", "\"tenantId\":\"evil\",\"maxAgents\":20")))
                .andExpect(status().isBadRequest());

        verify(fees, org.mockito.Mockito.never()).create(any(), any(), any());
    }

    @Test
    void badFieldsAreAnsweredWithFieldErrorsAndNothingIsCalled() throws Exception {
        mvc.perform(post(BASE + "/fee-schedules").contentType(MediaType.APPLICATION_JSON).content("""
                {"requestObject":{"scopeLevel":"galaxy","effectiveFrom":"01/01/2026","terms":{"feeType":"half","percentageBp":0}}}"""))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.responseObject[?(@.field=='scopeLevel')]").exists()).andExpect(jsonPath("$.responseObject[?(@.field=='effectiveFrom')]").exists())
                .andExpect(jsonPath("$.responseObject[?(@.field=='terms.feeType')]").exists()).andExpect(jsonPath("$.responseObject[?(@.field=='terms.percentageBp')]").exists());
    }

    @Test
    void anImpossibleDayAndADomainRefusalAreAnsweredAs400And409() throws Exception {
        mvc.perform(post(BASE + "/fee-schedules").contentType(MediaType.APPLICATION_JSON).content(FEE_BODY.replace("2026-01-01", "2026-02-30")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("effectiveFrom must be a real day written yyyy-MM-dd"));

        when(fees.create(eq(TENANT), eq(USER), any())).thenThrow(FranchiseException.conflict("Another rule of the same scope is already in force during part of this period"));
        mvc.perform(post(BASE + "/fee-schedules").contentType(MediaType.APPLICATION_JSON).content(FEE_BODY)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("CONFLICT"));
    }

    @Test
    void aFeeRowIsChangedByIdWithTheVersionAndTheOrganizationFromTheToken() throws Exception {
        when(fees.update(eq(TENANT), eq(USER), eq("fee-1"), any())).thenReturn(feeRow());

        mvc.perform(put(BASE + "/fee-schedules/fee-1").contentType(MediaType.APPLICATION_JSON)
                .content(FEE_BODY.replace("\"maxAgents\":20", "\"effectiveTo\":\"2026-12-31\",\"version\":3"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.id").value("fee-1"));

        ArgumentCaptor<FeeScheduleUseCase.Command> command = ArgumentCaptor.forClass(FeeScheduleUseCase.Command.class);
        verify(fees).update(eq(TENANT), eq(USER), eq("fee-1"), command.capture());
        assertThat(command.getValue().version()).isEqualTo(3L);
        assertThat(command.getValue().effectiveTo()).isEqualTo(LocalDate.parse("2026-12-31"));
    }

    @Test
    void theFeeListPassesTheFilterAndPageAndAnUnknownLevelIsA400() throws Exception {
        when(fees.list(eq(TENANT), any(), any())).thenReturn(new Paging.Result<>(List.of(feeRow()), 1, 5, 11));

        mvc.perform(get(BASE + "/fee-schedules").param("scopeLevel", "vertical").param("vertical", "ride").param("activeOn", "2026-10-31")
                .param("page", "1").param("size", "5")).andExpect(status().isOk()).andExpect(jsonPath("$.responseObject.totalElements").value(11))
                .andExpect(jsonPath("$.responseObject.items[0].id").value("fee-1")).andExpect(jsonPath("$.responseObject.page").value(1));

        ArgumentCaptor<ScopeFilter> filter = ArgumentCaptor.forClass(ScopeFilter.class);
        ArgumentCaptor<Paging.Query> page = ArgumentCaptor.forClass(Paging.Query.class);
        verify(fees).list(eq(TENANT), filter.capture(), page.capture());
        assertThat(filter.getValue()).isEqualTo(new ScopeFilter(ScopeLevel.VERTICAL, null, null, "ride", LocalDate.parse("2026-10-31")));
        assertThat(page.getValue()).isEqualTo(new Paging.Query(1, 5));

        mvc.perform(get(BASE + "/fee-schedules").param("scopeLevel", "galaxy")).andExpect(status().isBadRequest());
    }

    private static CommissionPlan planRow() {
        return new CommissionPlan("plan-1", TENANT, RuleScope.ofVertical("RIDE"), 2, LocalDate.parse("2026-01-01"), null, 1800, GstTreatment.INCLUSIVE, RoundingMode.HALF_UP,
                CommissionParty.OWNER, CashbackCondition.ALWAYS, CommissionParty.PLATFORM, null, null,
                List.of(new PlanLine(CommissionParty.PLATFORM, 6000), new PlanLine(CommissionParty.OWNER, 4000)));
    }

    private static final String PLAN_BODY = """
            {"requestObject":{"scopeLevel":"VERTICAL","vertical":"RIDE","effectiveFrom":"2026-01-01","gstTreatment":"INCLUSIVE","roundingMode":"half_up",
            "remainderParty":"owner","lines":[{"party":"platform","basisPoints":6000},{"party":"owner","valueType":"percentage","basisPoints":4000,"active":true},
            {"party":"agent","valueType":"fixed","fixedAmount":5}]}}""";

    @Test
    void aPlanIsCreatedWithItsLinesParsedAndAnsweredWithBothVersions() throws Exception {
        when(plans.create(eq(TENANT), eq(USER), any())).thenReturn(new CommissionPlanStore.Stored(planRow(), 0));

        mvc.perform(post(BASE + "/commission-plans").contentType(MediaType.APPLICATION_JSON).content(PLAN_BODY)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.responseObject.planVersion").value(2)).andExpect(jsonPath("$.responseObject.version").value(0))
                .andExpect(jsonPath("$.responseObject.lines[0].party").value("PLATFORM")).andExpect(jsonPath("$.responseObject.lines[0].valueType").value("PERCENTAGE"))
                .andExpect(jsonPath("$.responseObject.gstTreatment").value("INCLUSIVE"));

        ArgumentCaptor<CommissionPlanUseCase.Command> command = ArgumentCaptor.forClass(CommissionPlanUseCase.Command.class);
        verify(plans).create(eq(TENANT), eq(USER), command.capture());
        CommissionPlanUseCase.Command c = command.getValue();
        assertThat(c.roundingMode()).isEqualTo(RoundingMode.HALF_UP);
        assertThat(c.remainderParty()).isEqualTo(CommissionParty.OWNER);
        assertThat(c.cashbackCondition()).isNull();
        assertThat(c.lines()).extracting(PlanLine::party).containsExactly(CommissionParty.PLATFORM, CommissionParty.OWNER, CommissionParty.AGENT);
        assertThat(c.lines().get(2).isFixed()).isTrue();
        assertThat(c.lines().get(2).fixedAmount()).isEqualByComparingTo("5");
        assertThat(c.lines().get(0).active()).isTrue();
    }

    @Test
    void aPlanWithoutLinesOrWithAnUnknownPartyIsRefused() throws Exception {
        mvc.perform(post(BASE + "/commission-plans").contentType(MediaType.APPLICATION_JSON)
                .content("{\"requestObject\":{\"scopeLevel\":\"PLATFORM\",\"effectiveFrom\":\"2026-01-01\",\"lines\":[]}}")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.responseObject[?(@.field=='lines')]").exists());
        mvc.perform(post(BASE + "/commission-plans").contentType(MediaType.APPLICATION_JSON)
                .content("{\"requestObject\":{\"scopeLevel\":\"PLATFORM\",\"effectiveFrom\":\"2026-01-01\",\"lines\":[{\"party\":\"wizard\",\"basisPoints\":10000}]}}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("party must be one of")));
    }

    @Test
    void aFeeRowAReferralPlanAndAPayoutRuleCanEachBeReadByIdAndAnUnknownOneIs404() throws Exception {
        when(fees.get(TENANT, "fee-1")).thenReturn(feeRow());
        when(referrals.get(TENANT, "ref-1")).thenReturn(new ReferralPlan("ref-1", TENANT, RuleScope.ofFranchise("f1", null), ReferralRate.percentage(500), 1, 3, 1,
                LocalDate.parse("2026-01-01"), null, 0));
        when(payoutRules.get(TENANT, "rule-1")).thenReturn(new PayoutRule("rule-1", TENANT, RuleScope.platform(), new BigDecimal("100"), null, "INR", 1,
                LocalDate.parse("2026-01-01"), null, 0));
        when(fees.get(TENANT, "nope")).thenThrow(com.railcab.franchise.domain.FranchiseException.notFound("Fee schedule not found: nope"));

        mvc.perform(get(BASE + "/fee-schedules/fee-1")).andExpect(status().isOk()).andExpect(jsonPath("$.responseObject.id").exists());
        mvc.perform(get(BASE + "/referral-plans/ref-1")).andExpect(status().isOk()).andExpect(jsonPath("$.responseObject.id").value("ref-1"));
        mvc.perform(get(BASE + "/payout-rules/rule-1")).andExpect(status().isOk()).andExpect(jsonPath("$.responseObject.id").value("rule-1"));
        mvc.perform(get(BASE + "/fee-schedules/nope")).andExpect(status().isNotFound());
        verify(fees).get(TENANT, "fee-1");
        verify(referrals).get(TENANT, "ref-1");
        verify(payoutRules).get(TENANT, "rule-1");
    }

    @Test
    void aPlanIsReadChangedAndListedFlattened() throws Exception {
        var stored = new CommissionPlanStore.Stored(planRow(), 4);
        when(plans.get(TENANT, "plan-1")).thenReturn(stored);
        when(plans.update(eq(TENANT), eq(USER), eq("plan-1"), any())).thenReturn(stored);
        when(plans.list(eq(TENANT), any(), any())).thenReturn(new Paging.Result<>(List.of(stored), 0, 20, 1));

        mvc.perform(get(BASE + "/commission-plans/plan-1")).andExpect(status().isOk()).andExpect(jsonPath("$.responseObject.version").value(4))
                .andExpect(jsonPath("$.responseObject.planVersion").value(2)).andExpect(jsonPath("$.responseObject.scope.vertical").value("RIDE"));
        mvc.perform(put(BASE + "/commission-plans/plan-1").contentType(MediaType.APPLICATION_JSON).content(PLAN_BODY.replace("\"effectiveFrom\"", "\"version\":4,\"effectiveFrom\"")))
                .andExpect(status().isOk());
        mvc.perform(get(BASE + "/commission-plans").param("franchiseId", "f1")).andExpect(status().isOk()).andExpect(jsonPath("$.responseObject.items[0].id").value("plan-1"));

        ArgumentCaptor<CommissionPlanUseCase.Command> command = ArgumentCaptor.forClass(CommissionPlanUseCase.Command.class);
        verify(plans).update(eq(TENANT), eq(USER), eq("plan-1"), command.capture());
        assertThat(command.getValue().version()).isEqualTo(4L);
    }

    @Test
    void referralPlansAreCreatedChangedAndListed() throws Exception {
        ReferralPlan row = new ReferralPlan("ref-1", TENANT, RuleScope.ofFranchise("f1", null), ReferralRate.percentage(500), 1, 3, 1, LocalDate.parse("2026-01-01"), null, 0);
        when(referrals.create(eq(TENANT), eq(USER), any())).thenReturn(row);
        when(referrals.update(eq(TENANT), eq(USER), eq("ref-1"), any())).thenReturn(row);
        when(referrals.list(eq(TENANT), any(), any())).thenReturn(new Paging.Result<>(List.of(row), 0, 20, 1));
        String body = """
                {"requestObject":{"scopeLevel":"franchise","franchiseId":"f1","valueType":"percentage","basisPoints":500,"maxReferralsPerMember":3,
                "effectiveFrom":"2026-01-01","version":0}}""";

        mvc.perform(post(BASE + "/referral-plans").contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.responseObject.rate.basisPoints").value(500)).andExpect(jsonPath("$.responseObject.levels").value(1));
        mvc.perform(put(BASE + "/referral-plans/ref-1").contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isOk());
        mvc.perform(get(BASE + "/referral-plans")).andExpect(status().isOk()).andExpect(jsonPath("$.responseObject.totalElements").value(1));

        ArgumentCaptor<ReferralPlanUseCase.Command> command = ArgumentCaptor.forClass(ReferralPlanUseCase.Command.class);
        verify(referrals).create(eq(TENANT), eq(USER), command.capture());
        assertThat(command.getValue().rate()).isEqualTo(ReferralRate.percentage(500));
        assertThat(command.getValue().scope()).isEqualTo(RuleScope.ofFranchise("f1", null));
    }

    @Test
    void payoutRulesAreCreatedChangedAndListed() throws Exception {
        PayoutRule row = new PayoutRule("rule-1", TENANT, RuleScope.platform(), new BigDecimal("100"), null, "INR", 1, LocalDate.parse("2026-01-01"), null, 0);
        when(payoutRules.create(eq(TENANT), eq(USER), any())).thenReturn(row);
        when(payoutRules.update(eq(TENANT), eq(USER), eq("rule-1"), any())).thenReturn(row);
        when(payoutRules.list(eq(TENANT), any(), any())).thenReturn(new Paging.Result<>(List.of(row), 0, 20, 1));
        String body = """
                {"requestObject":{"scopeLevel":"platform","minimumAmount":100,"effectiveFrom":"2026-01-01","version":0,
                "fee":{"feeType":"percentage","percentageBp":200,"percentageBase":"payout_amount","gstTreatment":"exclusive","gstRateBp":1800}}}""";

        mvc.perform(post(BASE + "/payout-rules").contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.responseObject.minimumAmount.code").value("INR"))
                .andExpect(jsonPath("$.responseObject.minimumAmount.value").value(100));
        mvc.perform(put(BASE + "/payout-rules/rule-1").contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isOk());
        mvc.perform(get(BASE + "/payout-rules").param("cityCode", "BLR")).andExpect(status().isOk());

        ArgumentCaptor<PayoutRuleUseCase.Command> command = ArgumentCaptor.forClass(PayoutRuleUseCase.Command.class);
        verify(payoutRules).create(eq(TENANT), eq(USER), command.capture());
        assertThat(command.getValue().fee().percentageBp()).isEqualTo(200);
        assertThat(command.getValue().fee().gstRateBp()).isEqualTo(1800);
        assertThat(command.getValue().minimumAmount()).isEqualByComparingTo("100");
    }

    @Test
    void resolveShowsTheRuleAndTheScopeItCameFromAndFlattensAPlan() throws Exception {
        when(resolver.resolve(eq(TENANT), eq(RuleResolveUseCase.Kind.FEE_SCHEDULE), eq("f1"), eq("BLR"), eq("RIDE"), eq(LocalDate.parse("2026-10-31")), any()))
                .thenReturn(new RuleResolveUseCase.Resolution(RuleResolveUseCase.Kind.FEE_SCHEDULE, LocalDate.parse("2026-10-31"), RuleScope.ofCity("BLR", "RIDE"), feeRow()));
        when(resolver.resolve(eq(TENANT), eq(RuleResolveUseCase.Kind.COMMISSION_PLAN), any(), any(), any(), any(), any()))
                .thenReturn(new RuleResolveUseCase.Resolution(RuleResolveUseCase.Kind.COMMISSION_PLAN, LocalDate.parse("2026-10-31"), RuleScope.ofVertical("RIDE"), planRow()));
        when(resolver.resolve(eq(TENANT), eq(RuleResolveUseCase.Kind.PAYOUT_RULE), any(), any(), any(), any(), any()))
                .thenThrow(FranchiseException.notFound("No PAYOUT_RULE is in force"));

        mvc.perform(get(BASE + "/rules/resolve").param("kind", "fee_schedule").param("franchiseId", "f1").param("cityCode", "BLR").param("vertical", "RIDE")
                .param("date", "2026-10-31")).andExpect(status().isOk()).andExpect(jsonPath("$.responseObject.scope.level").value("CITY_VERTICAL"))
                .andExpect(jsonPath("$.responseObject.rule.id").value("fee-1")).andExpect(jsonPath("$.responseObject.kind").value("FEE_SCHEDULE"));
        mvc.perform(get(BASE + "/rules/resolve").param("kind", "COMMISSION_PLAN")).andExpect(status().isOk()).andExpect(jsonPath("$.responseObject.rule.planVersion").value(2));
        mvc.perform(get(BASE + "/rules/resolve").param("kind", "PAYOUT_RULE")).andExpect(status().isNotFound());
        mvc.perform(get(BASE + "/rules/resolve").param("kind", "nonsense")).andExpect(status().isBadRequest());
        mvc.perform(get(BASE + "/rules/resolve")).andExpect(status().isBadRequest());
    }

    @Test
    void aPlaceTypePlanIsCreatedWithItsTypeAndCountryAndTheScopeLevelIsAccepted() throws Exception {
        when(plans.create(eq(TENANT), eq(USER), any())).thenReturn(new CommissionPlanStore.Stored(planRow(), 0));

        mvc.perform(post(BASE + "/commission-plans").contentType(MediaType.APPLICATION_JSON).content(PLAN_BODY
                .replace("\"scopeLevel\":\"VERTICAL\"", "\"scopeLevel\":\"place_type_vertical\",\"placeType\":\"city\",\"countryCode\":\"in\"")))
                .andExpect(status().isCreated());

        ArgumentCaptor<CommissionPlanUseCase.Command> command = ArgumentCaptor.forClass(CommissionPlanUseCase.Command.class);
        verify(plans).create(eq(TENANT), eq(USER), command.capture());
        assertThat(command.getValue().scope()).isEqualTo(RuleScope.ofPlaceType(LocationType.CITY, "IN", "RIDE"));
    }

    @Test
    void anUnknownPlaceTypeOrCountryOrAPlaceTypeOnAnotherLevelIsRefusedAndOtherRulesCannotUseTheLevel() throws Exception {
        String base = PLAN_BODY.replace("\"scopeLevel\":\"VERTICAL\"", "\"scopeLevel\":\"place_type_vertical\"");
        mvc.perform(post(BASE + "/commission-plans").contentType(MediaType.APPLICATION_JSON)
                .content(base.replace("\"scopeLevel\"", "\"placeType\":\"galaxy\",\"scopeLevel\""))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.responseObject[?(@.field=='placeType')]").exists());
        mvc.perform(post(BASE + "/commission-plans").contentType(MediaType.APPLICATION_JSON)
                .content(base.replace("\"scopeLevel\"", "\"placeType\":\"city\",\"countryCode\":\"india\",\"scopeLevel\""))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.responseObject[?(@.field=='countryCode')]").exists());
        // no place type on a place-type scope, and a place type on a vertical scope
        mvc.perform(post(BASE + "/commission-plans").contentType(MediaType.APPLICATION_JSON).content(base)).andExpect(status().isBadRequest());
        mvc.perform(post(BASE + "/commission-plans").contentType(MediaType.APPLICATION_JSON)
                .content(PLAN_BODY.replace("\"scopeLevel\"", "\"placeType\":\"city\",\"scopeLevel\""))).andExpect(status().isBadRequest());
        mvc.perform(post(BASE + "/fee-schedules").contentType(MediaType.APPLICATION_JSON)
                .content(FEE_BODY.replace("city_vertical", "place_type_vertical"))).andExpect(status().isBadRequest());
    }

    @Test
    void thePlaceTypePatternListsExactlyTheLocationTypes() {
        for (LocationType type : LocationType.values()) {
            assertThat(type.name()).matches(WebConstants.LOCATION_TYPE_PATTERN);
            assertThat(WebConstants.LOCATION_TYPE_MESSAGE).contains(type.name());
        }
        assertThat(WebConstants.LOCATION_TYPE_PATTERN.split("\\|")).hasSize(LocationType.values().length);
    }

    @Test
    void resolveForwardsASimulatedPlaceAndShowsWhatTheTierFound() throws Exception {
        when(resolver.resolve(eq(TENANT), eq(RuleResolveUseCase.Kind.COMMISSION_PLAN), any(), any(), eq("RIDE"), any(),
                eq(new PlaceKey(LocationType.CITY, "IN"))))
                .thenReturn(new RuleResolveUseCase.Resolution(RuleResolveUseCase.Kind.COMMISSION_PLAN, LocalDate.parse("2026-10-31"), RuleScope.ofVertical("RIDE"), planRow(),
                        PlaceTypeTierMode.SHADOW, RuleScope.ofPlaceType(LocationType.CITY, "IN", "RIDE"), planRow()));

        mvc.perform(get(BASE + "/rules/resolve").param("kind", "COMMISSION_PLAN").param("vertical", "RIDE").param("placeType", "city").param("countryCode", "in"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.responseObject.scope.level").value("VERTICAL"))
                .andExpect(jsonPath("$.responseObject.tierMode").value("SHADOW"))
                .andExpect(jsonPath("$.responseObject.tierScope.level").value("PLACE_TYPE_VERTICAL"))
                .andExpect(jsonPath("$.responseObject.tierScope.placeType").value("CITY"))
                .andExpect(jsonPath("$.responseObject.tierRule.planVersion").value(2));
        mvc.perform(get(BASE + "/rules/resolve").param("kind", "COMMISSION_PLAN").param("placeType", "galaxy")).andExpect(status().isBadRequest());
    }

    @Test
    void aCallerWithoutAnOrganizationIsRefused() throws Exception {
        var auth = new UsernamePasswordAuthenticationToken(USER, null, List.of());
        auth.setDetails(new CallerDetails(null, false));
        SecurityContextHolder.getContext().setAuthentication(auth);

        mvc.perform(get(BASE + "/fee-schedules")).andExpect(status().isBadRequest());
    }
}
