package com.railcab.franchise.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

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
import com.railcab.franchise.application.NamedPlanUseCase;
import com.railcab.franchise.application.PayoutRuleUseCase;
import com.railcab.franchise.application.ReferralPlanUseCase;
import com.railcab.franchise.application.RuleResolveUseCase;
import com.railcab.franchise.common.CommonRequestMapper;
import com.railcab.franchise.common.GlobalExceptionHandler;
import com.railcab.franchise.config.security.CallerDetails;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.commission.ReferralRate;
import com.railcab.franchise.domain.fee.FeeSchedule;
import com.railcab.franchise.domain.fee.FeeTerms;
import com.railcab.franchise.domain.fee.FeeValueType;
import com.railcab.franchise.domain.fee.GstTreatment;
import com.railcab.franchise.domain.named.NamedPlanKind;
import com.railcab.franchise.domain.referral.ReferralPlan;
import com.railcab.franchise.domain.rule.RuleScope;

import jakarta.validation.Validation;

/**
 * Named plans through the money-rule endpoints: a PLAN rule is registered in the catalogue (by code, or by a name its code is made
 * from) before it is saved, every fee and referral answer carries the plan's name, and payout rules cannot be named plans.
 */
class NamedPlanRulesControllerTest {
    private static final String TENANT = "org-a";
    private static final String USER = "admin-1";
    private static final String BASE = "/api/v1/franchise";
    private static final LocalDate DAY = LocalDate.parse("2026-01-01");

    private final FeeScheduleUseCase fees = mock(FeeScheduleUseCase.class);
    private final CommissionPlanUseCase plans = mock(CommissionPlanUseCase.class);
    private final ReferralPlanUseCase referrals = mock(ReferralPlanUseCase.class);
    private final NamedPlanUseCase namedPlans = mock(NamedPlanUseCase.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        var auth = new UsernamePasswordAuthenticationToken(USER, null, List.of());
        auth.setDetails(new CallerDetails(TENANT, false));
        SecurityContextHolder.getContext().setAuthentication(auth);
        CommonRequestMapper mapper = new CommonRequestMapper(new ObjectMapper(), Validation.buildDefaultValidatorFactory().getValidator());
        mvc = MockMvcBuilders.standaloneSetup(new MoneyRuleController(fees, plans, referrals, mock(PayoutRuleUseCase.class), mock(RuleResolveUseCase.class),
                mapper, namedPlans)).setControllerAdvice(new GlobalExceptionHandler()).build();
        when(namedPlans.register(any(), any(), any(), any(), any())).thenAnswer(call -> call.getArgument(3));
        when(namedPlans.names(eq(TENANT), any())).thenReturn(Map.of());
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private static FeeSchedule fee(RuleScope scope) {
        return new FeeSchedule("fee-1", TENANT, scope, new FeeTerms(FeeValueType.FIXED, new BigDecimal("500"), null, null, null, null,
                GstTreatment.INCLUSIVE, 1800), "INR", null, null, 1, DAY, null, 0);
    }

    @Test
    void aNewNamedFeePlanIsRegisteredByNameWithACodeMadeFromItAndAnswersWithItsName() throws Exception {
        RuleScope scope = RuleScope.ofPlan("STARTER_FEE", "MATRIMONY");
        when(fees.create(eq(TENANT), eq(USER), any())).thenReturn(fee(scope));
        when(namedPlans.names(TENANT, NamedPlanKind.FEE_SCHEDULE)).thenReturn(Map.of("STARTER_FEE", "Starter fee"));

        mvc.perform(post(BASE + "/fee-schedules").contentType(MediaType.APPLICATION_JSON).content("""
                {"requestObject":{"scopeLevel":"plan","vertical":"matrimony","planName":"Starter fee","effectiveFrom":"2026-01-01",
                "terms":{"feeType":"fixed","fixedAmount":500,"gstTreatment":"inclusive"}}}""")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.responseObject.id").value("fee-1"))
                .andExpect(jsonPath("$.responseObject.scope.level").value("PLAN"))
                .andExpect(jsonPath("$.responseObject.scope.planCode").value("STARTER_FEE"))
                .andExpect(jsonPath("$.responseObject.planName").value("Starter fee"))
                .andExpect(jsonPath("$.responseObject.terms.gstRateBp").value(1800));

        verify(namedPlans).register(TENANT, USER, NamedPlanKind.FEE_SCHEDULE, scope, "Starter fee");
        ArgumentCaptor<FeeScheduleUseCase.Command> command = ArgumentCaptor.forClass(FeeScheduleUseCase.Command.class);
        verify(fees).create(eq(TENANT), eq(USER), command.capture());
        assertThat(command.getValue().scope()).isEqualTo(scope);
    }

    @Test
    void anExistingPlanIsPickedByCodeAndANewVersionOfACommissionPlanIsSavedUnderIt() throws Exception {
        when(plans.create(eq(TENANT), eq(USER), any())).thenThrow(FranchiseException.conflict("Another rule of the same scope is already in force"));

        mvc.perform(post(BASE + "/commission-plans").contentType(MediaType.APPLICATION_JSON).content("""
                {"requestObject":{"scopeLevel":"PLAN","vertical":"RIDE","planCode":"gold","effectiveFrom":"2026-01-01",
                "lines":[{"party":"platform","basisPoints":1000},{"party":"owner","basisPoints":9000}]}}""")).andExpect(status().isConflict());

        ArgumentCaptor<CommissionPlanUseCase.Command> command = ArgumentCaptor.forClass(CommissionPlanUseCase.Command.class);
        verify(plans).create(eq(TENANT), eq(USER), command.capture());
        assertThat(command.getValue().scope()).isEqualTo(RuleScope.ofPlan("GOLD", "RIDE"));
        verify(namedPlans).register(TENANT, USER, NamedPlanKind.COMMISSION_PLAN, RuleScope.ofPlan("GOLD", "RIDE"), null);
    }

    @Test
    void aCatalogueRefusalStopsTheRuleBeforeItIsSaved() throws Exception {
        when(namedPlans.register(any(), any(), any(), any(), any())).thenThrow(FranchiseException.invalid("A new named plan needs a name"));

        mvc.perform(post(BASE + "/referral-plans").contentType(MediaType.APPLICATION_JSON).content("""
                {"requestObject":{"scopeLevel":"plan","vertical":"ride","planCode":"new","valueType":"percentage","basisPoints":100,
                "effectiveFrom":"2026-01-01"}}""")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("A new named plan needs a name"));

        verify(referrals, never()).create(any(), any(), any());
    }

    @Test
    void listsCarryThePlanNameOnlyForNamedPlansAndOtherScopesAreRegisteredUnchanged() throws Exception {
        RuleScope named = RuleScope.ofPlan("REF_2", "RIDE");
        ReferralPlan namedPlan = new ReferralPlan("r1", TENANT, named, ReferralRate.percentage(200), 1, null, 1, DAY, null, 0);
        ReferralPlan verticalPlan = new ReferralPlan("r2", TENANT, RuleScope.ofVertical("RIDE"), ReferralRate.percentage(100), 1, null, 1, DAY, null, 0);
        when(referrals.list(eq(TENANT), any(), any())).thenReturn(new Paging.Result<>(List.of(namedPlan, verticalPlan), 0, 20, 2));
        when(namedPlans.names(TENANT, NamedPlanKind.REFERRAL_PLAN)).thenReturn(Map.of("REF_2", "Referral 2%"));

        mvc.perform(get(BASE + "/referral-plans").param("scopeLevel", "plan").param("vertical", "ride")).andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.items[0].planName").value("Referral 2%"))
                .andExpect(jsonPath("$.responseObject.items[0].scope.planCode").value("REF_2"))
                .andExpect(jsonPath("$.responseObject.items[1].planName").doesNotExist())
                .andExpect(jsonPath("$.responseObject.items[1].id").value("r2"));

        when(fees.create(eq(TENANT), eq(USER), any())).thenReturn(fee(RuleScope.ofVertical("RIDE")));
        mvc.perform(post(BASE + "/fee-schedules").contentType(MediaType.APPLICATION_JSON).content("""
                {"requestObject":{"scopeLevel":"vertical","vertical":"ride","planName":"ignored","effectiveFrom":"2026-01-01",
                "terms":{"feeType":"fixed","fixedAmount":500,"gstTreatment":"inclusive"}}}""")).andExpect(status().isCreated());
        verify(namedPlans).register(TENANT, USER, NamedPlanKind.FEE_SCHEDULE, RuleScope.ofVertical("RIDE"), "ignored");
    }

    @Test
    void aPayoutRuleCannotBeANamedPlan() throws Exception {
        mvc.perform(post(BASE + "/payout-rules").contentType(MediaType.APPLICATION_JSON).content("""
                {"requestObject":{"scopeLevel":"plan","vertical":"ride","effectiveFrom":"2026-01-01"}}""")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.responseObject[?(@.field=='scopeLevel')]").exists());
    }
}
