package com.railcab.franchise.adapter.in.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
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
import com.railcab.franchise.application.DirectOrganizationUseCase;
import com.railcab.franchise.application.FranchisePlanUseCase;
import com.railcab.franchise.application.FranchiseUseCase;
import com.railcab.franchise.common.CommonRequestMapper;
import com.railcab.franchise.common.GlobalExceptionHandler;
import com.railcab.franchise.config.security.CallerDetails;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.FranchiseModels.AddAgentCommand;
import com.railcab.franchise.domain.FranchiseModels.AgentView;
import com.railcab.franchise.domain.FranchiseModels.ApplicationTerms;
import com.railcab.franchise.domain.FranchiseModels.CreateFranchiseCommand;
import com.railcab.franchise.domain.FranchiseModels.FranchisePlan;
import com.railcab.franchise.domain.FranchiseModels.FranchisePlans;
import com.railcab.franchise.domain.FranchiseModels.FranchiseView;
import com.railcab.franchise.domain.FranchiseModels.PlanCommand;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.location.LocationLevel;
import com.railcab.franchise.domain.location.LocationRef;
import com.railcab.franchise.domain.location.LocationType;
import com.railcab.franchise.domain.plan.PlanFilter;
import com.railcab.franchise.domain.plan.PlanScope;
import com.railcab.franchise.domain.plan.ResolutionRule;
import com.railcab.franchise.domain.plan.ResolvedPlan;
import com.railcab.resilient.DownstreamUnavailableException;

import jakarta.validation.Validation;

/** The franchise endpoints: identity and organization come from the token, bodies are validated, failures use the standard envelope. */
class FranchiseControllerTest {
    private static final String TENANT = "org-a";
    private static final String USER = "user-1";

    private final FranchiseUseCase useCase = mock(FranchiseUseCase.class);
    private final FranchisePlanUseCase plans = mock(FranchisePlanUseCase.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        var auth = new UsernamePasswordAuthenticationToken(USER, null, List.of());
        auth.setDetails(new CallerDetails(TENANT, false));
        SecurityContextHolder.getContext().setAuthentication(auth);
        CommonRequestMapper mapper = new CommonRequestMapper(new ObjectMapper(), Validation.buildDefaultValidatorFactory().getValidator());
        mvc = MockMvcBuilders.standaloneSetup(new FranchiseController(useCase, plans, mapper)).setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private static FranchiseView view() {
        return FranchiseView.of("f1", "RBM-00001", "RBM-00001", USER, "ACTIVE", List.of());
    }

    @Test
    void aPlanDetailUsesTheSessionOrganizationAndKeepsTheMoneyEnvelope() throws Exception {
        FranchisePlan plan = new FranchisePlan("p1", "MATRIMONY", "IN", "India", "", "", "", 5, new BigDecimal("1000.50"), "INR");
        when(plans.get(TENANT, "p1")).thenReturn(plan);
        mvc.perform(get("/api/v1/franchise/plans/p1").param("tenantId", "other-org"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.responseObject.id").value("p1"))
                .andExpect(jsonPath("$.responseObject.fee.code").value("INR"))
                .andExpect(jsonPath("$.responseObject.fee.value").value(1000.50));
        verify(plans).get(TENANT, "p1");
    }

    @Test
    void aMissingOrForeignPlanDetailReturnsNotFound() throws Exception {
        when(plans.get(TENANT, "foreign")).thenThrow(FranchiseException.notFound("Franchise plan not found: foreign"));
        mvc.perform(get("/api/v1/franchise/plans/foreign"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void openingAFranchiseTakesTheOrganizationAndActorFromTheTokenAndAnswers201() throws Exception {
        when(useCase.create(eq(TENANT), eq(USER), any())).thenReturn(view());

        mvc.perform(post("/api/v1/franchise").contentType(MediaType.APPLICATION_JSON).content("""
                {"requestObject":{"applications":[{"applicationCode":"MATRIMONY","agentLimit":5,"fee":{"code":"aed","value":1000.50}}],
                "ownerEmail":"o@x.co","ownerName":"Owner","tenantId":"evil"}}""".replace("\"tenantId\":\"evil\"", "\"ownerPhone\":\"99\"")))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.responseObject.code").value("RBM-00001")).andExpect(jsonPath("$.responseObject.unitId").value("f1"));

        ArgumentCaptor<CreateFranchiseCommand> command = ArgumentCaptor.forClass(CreateFranchiseCommand.class);
        verify(useCase).create(eq(TENANT), eq(USER), command.capture());
        org.assertj.core.api.Assertions.assertThat(command.getValue().applications()).singleElement().satisfies(t -> {
            org.assertj.core.api.Assertions.assertThat(t.applicationCode()).isEqualTo("MATRIMONY");
            org.assertj.core.api.Assertions.assertThat(t.agentLimit()).isEqualTo(5);
            org.assertj.core.api.Assertions.assertThat(t.fee()).isEqualByComparingTo("1000.50");
            org.assertj.core.api.Assertions.assertThat(t.currency()).isEqualTo("AED");
        });
        org.assertj.core.api.Assertions.assertThat(command.getValue().ownerPhone()).isEqualTo("99");
    }

    @Test
    void aBodyThatBreaksTheRulesIsA400WithFieldErrorsAndNothingIsCalled() throws Exception {
        mvc.perform(post("/api/v1/franchise").contentType(MediaType.APPLICATION_JSON).content("""
                {"requestObject":{"applications":[{"applicationCode":"","agentLimit":0,"fee":-1}],"ownerEmail":"not-an-email"}}"""))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.success").value(false)).andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.responseObject").isArray());
        mvc.perform(post("/api/v1/franchise").contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/franchise").contentType(MediaType.APPLICATION_JSON).content("not json")).andExpect(status().isBadRequest());
        org.mockito.Mockito.verifyNoInteractions(useCase);
    }

    @Test
    void aTokenWithoutAnOrganizationIsRefused() throws Exception {
        var auth = new UsernamePasswordAuthenticationToken(USER, null, List.of());
        auth.setDetails(new CallerDetails(null, false));
        SecurityContextHolder.getContext().setAuthentication(auth);

        mvc.perform(get("/api/v1/franchise")).andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("The caller is not associated with an organization"));
    }

    @Test
    void theListAndTheDetailFlagActiveFranchisesOfAnOrganizationThatIsNowDirect() throws Exception {
        DirectOrganizationUseCase direct = mock(DirectOrganizationUseCase.class);
        CommonRequestMapper mapper = new CommonRequestMapper(new ObjectMapper(), Validation.buildDefaultValidatorFactory().getValidator());
        MockMvc withCheck = MockMvcBuilders.standaloneSetup(new FranchiseController(useCase, plans, mapper, direct))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
        FranchiseView closed = FranchiseView.of("f2", "RBM-00002", "RBM-00002", USER, "CLOSED", List.of());
        when(useCase.listAll(TENANT)).thenReturn(List.of(view(), closed));
        when(useCase.get(TENANT, "f1")).thenReturn(view());
        when(direct.directWithActiveFranchises(eq(TENANT), any())).thenReturn(true);

        withCheck.perform(get("/api/v1/franchise")).andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject[0].activeInDirectOrganization").value(true))
                .andExpect(jsonPath("$.responseObject[1].activeInDirectOrganization").value(false));
        withCheck.perform(get("/api/v1/franchise/f1")).andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.activeInDirectOrganization").value(true));

        when(direct.directWithActiveFranchises(eq(TENANT), any())).thenReturn(false);
        withCheck.perform(get("/api/v1/franchise")).andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject[0].activeInDirectOrganization").value(false));
    }

    @Test
    void withoutTheModelCheckNothingIsFlagged() throws Exception {
        when(useCase.listAll(TENANT)).thenReturn(List.of(view()));
        when(useCase.listMine(TENANT, USER)).thenReturn(List.of(view()));

        mvc.perform(get("/api/v1/franchise")).andExpect(status().isOk()).andExpect(jsonPath("$.responseObject[0].activeInDirectOrganization").value(false));
        mvc.perform(get("/api/v1/franchise/mine")).andExpect(status().isOk()).andExpect(jsonPath("$.responseObject[0].activeInDirectOrganization").value(false));
    }

    @Test
    void listsAreReadForTheOrganizationAndMineForTheCaller() throws Exception {
        when(useCase.listAll(TENANT)).thenReturn(List.of(view()));
        when(useCase.listMine(TENANT, USER)).thenReturn(List.of(view()));

        mvc.perform(get("/api/v1/franchise")).andExpect(status().isOk()).andExpect(jsonPath("$.responseObject[0].code").value("RBM-00001"));
        mvc.perform(get("/api/v1/franchise/mine")).andExpect(status().isOk()).andExpect(jsonPath("$.responseObject[0].ownerUserId").value(USER));
    }

    @Test
    void plansCanBeListedAddedChangedAndDeleted() throws Exception {
        when(plans.plans(TENANT)).thenReturn(new FranchisePlans("INR", List.of()));
        FranchisePlan plan = new FranchisePlan("p1", "MATRIMONY", "IN", "India", "", "", "", 20, BigDecimal.TEN, "INR");
        when(plans.create(eq(TENANT), eq(USER), any(PlanCommand.class))).thenReturn(plan);
        when(plans.update(eq(TENANT), eq(USER), eq("p1"), any(PlanCommand.class))).thenReturn(plan);
        String body = "{\"requestObject\":{\"applicationCode\":\"MATRIMONY\",\"countryCode\":\"IN\",\"agentLimit\":20,\"fee\":10}}";

        mvc.perform(get("/api/v1/franchise/plans")).andExpect(status().isOk()).andExpect(jsonPath("$.responseObject.defaultCurrency").value("INR"));
        mvc.perform(post("/api/v1/franchise/plans").contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isCreated());
        mvc.perform(put("/api/v1/franchise/plans/p1").contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.id").value("p1"));
        mvc.perform(delete("/api/v1/franchise/plans/p1")).andExpect(status().isOk()).andExpect(jsonPath("$.message").value("Franchise plan deleted"));
        verify(plans).delete(TENANT, USER, "p1");
    }

    @Test
    void thePlanListIsUnpagedWithoutFiltersAndPagedAndFilteredWithThem() throws Exception {
        when(plans.plans(TENANT)).thenReturn(new FranchisePlans("INR", List.of()));
        when(plans.search(eq(TENANT), any(PlanFilter.class), any(Paging.Query.class))).thenReturn(new FranchisePlans("INR", List.of(), List.of("IN"), 2, 10, 55));

        mvc.perform(get("/api/v1/franchise/plans")).andExpect(status().isOk());
        verify(plans).plans(TENANT);

        mvc.perform(get("/api/v1/franchise/plans").param("applicationCode", "MATRIMONY").param("scope", "type_default").param("locationType", "town")
                .param("level", "urban").param("stateId", "s1").param("districtId", "d1").param("q", " nuz ").param("page", "2").param("size", "10"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.responseObject.totalElements").value(55))
                .andExpect(jsonPath("$.responseObject.page").value(2)).andExpect(jsonPath("$.responseObject.agentWalletMultiplier").value(2));
        ArgumentCaptor<PlanFilter> filter = ArgumentCaptor.forClass(PlanFilter.class);
        verify(plans).search(eq(TENANT), filter.capture(), eq(new Paging.Query(2, 10)));
        org.assertj.core.api.Assertions.assertThat(filter.getValue()).isEqualTo(new PlanFilter("MATRIMONY", PlanScope.TYPE_DEFAULT, LocationType.TOWN,
                LocationLevel.URBAN, "s1", "d1", "nuz"));

        mvc.perform(get("/api/v1/franchise/plans").param("size", "7")).andExpect(status().isOk());
        verify(plans).search(eq(TENANT), eq(PlanFilter.none()), eq(new Paging.Query(0, 7)));
        mvc.perform(get("/api/v1/franchise/plans").param("scope", "planet")).andExpect(status().isBadRequest());
    }

    @Test
    void aPlanIsCreatedForAPlaceOrAsATypeDefaultFromTheNewFields() throws Exception {
        FranchisePlan plan = new FranchisePlan("p1", "MATRIMONY", "IN", "India", "", "", "", 20, BigDecimal.TEN, "INR");
        when(plans.create(eq(TENANT), eq(USER), any(PlanCommand.class))).thenReturn(plan);

        mvc.perform(post("/api/v1/franchise/plans").contentType(MediaType.APPLICATION_JSON).content(
                "{\"requestObject\":{\"applicationCode\":\"MATRIMONY\",\"locationId\":\" loc-1 \",\"agentLimit\":20,\"fee\":10}}"))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/v1/franchise/plans").contentType(MediaType.APPLICATION_JSON).content(
                "{\"requestObject\":{\"applicationCode\":\"MATRIMONY\",\"countryCode\":\"IN\",\"scopeType\":\"TOWN\",\"scopeLocationId\":\"d1\","
                        + "\"agentLimit\":20,\"fee\":10}}")).andExpect(status().isCreated());

        ArgumentCaptor<PlanCommand> command = ArgumentCaptor.forClass(PlanCommand.class);
        verify(plans, org.mockito.Mockito.times(2)).create(eq(TENANT), eq(USER), command.capture());
        org.assertj.core.api.Assertions.assertThat(command.getAllValues().get(0).locationId()).isEqualTo("loc-1");
        org.assertj.core.api.Assertions.assertThat(command.getAllValues().get(0).scopeType()).isNull();
        org.assertj.core.api.Assertions.assertThat(command.getAllValues().get(1).scopeType()).isEqualTo("TOWN");
        org.assertj.core.api.Assertions.assertThat(command.getAllValues().get(1).scopeLocationId()).isEqualTo("d1");
    }

    @Test
    void thePlanThatAppliesToAPlaceIsResolvedWithItsRuleAndSource() throws Exception {
        FranchisePlan plan = new FranchisePlan("p1", "MATRIMONY", "IN", "India", "", "", "", 20, BigDecimal.TEN, "INR");
        LocationRef district = new LocationRef("d1", LocationType.DISTRICT, "KR", "Krishna");
        when(plans.resolve(TENANT, "MATRIMONY", "t1")).thenReturn(new ResolvedPlan(plan, ResolutionRule.TYPE_DEFAULT, district, List.of(district)));
        when(plans.resolve(TENANT, "MATRIMONY", "gone")).thenThrow(FranchiseException.notFound("No franchise plan applies to this place for MATRIMONY"));

        mvc.perform(get("/api/v1/franchise/plans/resolve").param("applicationCode", "MATRIMONY").param("locationId", "t1")).andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.rule").value("TYPE_DEFAULT")).andExpect(jsonPath("$.responseObject.inherited").value(true))
                .andExpect(jsonPath("$.responseObject.source.name").value("Krishna")).andExpect(jsonPath("$.responseObject.plan.id").value("p1"));
        mvc.perform(get("/api/v1/franchise/plans/resolve").param("applicationCode", "MATRIMONY").param("locationId", "gone"))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/franchise/plans/resolve")).andExpect(status().isBadRequest());
    }

    @Test
    void applicationsAreAddedChangedAndMorePlacesRequested() throws Exception {
        when(useCase.addApplication(eq(TENANT), eq(USER), eq("f1"), any())).thenReturn(view());
        when(useCase.updateApplication(eq(TENANT), eq("f1"), any())).thenReturn(view());

        mvc.perform(post("/api/v1/franchise/f1/applications").contentType(MediaType.APPLICATION_JSON)
                .content("{\"requestObject\":{\"applicationCode\":\"RIDE\",\"agentLimit\":3,\"fee\":5}}")).andExpect(status().isCreated());
        mvc.perform(put("/api/v1/franchise/f1/applications/RIDE").contentType(MediaType.APPLICATION_JSON)
                .content("{\"requestObject\":{\"agentLimit\":9,\"fee\":6}}")).andExpect(status().isOk());
        mvc.perform(post("/api/v1/franchise/f1/applications/RIDE/more-agents").contentType(MediaType.APPLICATION_JSON)
                .content("{\"requestObject\":{\"agents\":4,\"note\":\"busy\"}}")).andExpect(status().isAccepted())
                .andExpect(jsonPath("$.message").value("Request sent to the administrator"));

        verify(useCase).updateApplication(TENANT, "f1", new ApplicationTerms("RIDE", 9, new BigDecimal("6.00"), "INR"));
        verify(useCase).requestMoreAgents(TENANT, USER, "f1", "RIDE", 4, "busy");
    }

    @Test
    void theAgentRoleLinkEndpointsAreGone() throws Exception {
        mvc.perform(post("/api/v1/franchise/agent-roles").contentType(MediaType.APPLICATION_JSON)
                .content("{\"requestObject\":{\"applicationCode\":\"MATRIMONY\",\"roleCode\":\"SALES\"}}"))
                // "agent-roles" now reads as a franchise id of GET /{franchiseId}, so a POST there is refused as a wrong method.
                .andExpect(status().isMethodNotAllowed());
        mvc.perform(get("/api/v1/franchise/f1/agent-roles")).andExpect(status().isNotFound());
        mvc.perform(delete("/api/v1/franchise/agent-roles/MATRIMONY/SALES")).andExpect(status().isNotFound());
        org.mockito.Mockito.verifyNoInteractions(useCase);
    }

    @Test
    void anAdministratorReadsOneFranchiseAndAnUnknownOneIs404() throws Exception {
        when(useCase.get(TENANT, "f1")).thenReturn(view().withOwner("Ravi", "ravi@example.com"));
        when(useCase.get(TENANT, "f9")).thenThrow(FranchiseException.notFound("Franchise not found: f9"));

        mvc.perform(get("/api/v1/franchise/f1")).andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.code").value("RBM-00001"))
                .andExpect(jsonPath("$.responseObject.ownerName").value("Ravi"));
        mvc.perform(get("/api/v1/franchise/f9")).andExpect(status().isNotFound());
    }

    @Test
    void theStatusIsSetFromTheBodyAndAnUnknownStatusIsA400() throws Exception {
        when(useCase.setStatus(TENANT, USER, "f1", "suspended")).thenReturn(view());
        when(useCase.setStatus(TENANT, USER, "f2", "ACTIVE")).thenThrow(FranchiseException.conflict("taken"));

        mvc.perform(put("/api/v1/franchise/f1/status").contentType(MediaType.APPLICATION_JSON)
                .content("{\"requestObject\":{\"status\":\"suspended\"}}")).andExpect(status().isOk());
        mvc.perform(put("/api/v1/franchise/f2/status").contentType(MediaType.APPLICATION_JSON)
                .content("{\"requestObject\":{\"status\":\"ACTIVE\"}}")).andExpect(status().isConflict());
        mvc.perform(put("/api/v1/franchise/f1/status").contentType(MediaType.APPLICATION_JSON)
                .content("{\"requestObject\":{\"status\":\"DELETED\"}}")).andExpect(status().isBadRequest());
        mvc.perform(put("/api/v1/franchise/f1/status").contentType(MediaType.APPLICATION_JSON)
                .content("{\"requestObject\":{}}")).andExpect(status().isBadRequest());
        verify(useCase, org.mockito.Mockito.times(2)).setStatus(eq(TENANT), eq(USER), any(), any());
    }

    @Test
    void anOwnerRemovesAnAgentAndAnUnknownAgentIs404() throws Exception {
        org.mockito.Mockito.doThrow(FranchiseException.notFound("Agent not found: m9")).when(useCase).removeAgent(TENANT, USER, "f1", "m9");

        mvc.perform(delete("/api/v1/franchise/f1/agents/m1")).andExpect(status().isOk()).andExpect(jsonPath("$.message").value("Agent removed"));
        mvc.perform(delete("/api/v1/franchise/f1/agents/m9")).andExpect(status().isNotFound());
        verify(useCase).removeAgent(TENANT, USER, "f1", "m1");
    }

    @Test
    void agentsAreListedAndAddedByTheCaller() throws Exception {
        AgentView agent = new AgentView("m1", "u9", "Asha", "a@x.co", null, "MATRIMONY");
        when(useCase.agents(TENANT, USER, "f1")).thenReturn(List.of(agent));
        when(useCase.addAgent(eq(TENANT), eq(USER), eq("f1"), any())).thenReturn(agent);

        mvc.perform(get("/api/v1/franchise/f1/agents")).andExpect(status().isOk()).andExpect(jsonPath("$.responseObject[0].employeeId").value("m1"));
        mvc.perform(post("/api/v1/franchise/f1/agents").contentType(MediaType.APPLICATION_JSON)
                .content("{\"requestObject\":{\"applicationCode\":\"MATRIMONY\",\"fullName\":\"Asha\",\"email\":\"a@x.co\",\"roleCode\":\"SALES\"}}"))
                .andExpect(status().isCreated());
        verify(useCase).addAgent(TENANT, USER, "f1", new AddAgentCommand("MATRIMONY", "Asha", "a@x.co", null));
    }

    @Test
    void anAdministratorAddsAndRemovesAnAgentOfAnyFranchiseUnderTheAdminPath() throws Exception {
        AgentView agent = new AgentView("m1", "u9", "Asha", "a@x.co", null, "MATRIMONY");
        when(useCase.addAgentAsAdmin(eq(TENANT), eq(USER), eq("f1"), any())).thenReturn(agent);
        org.mockito.Mockito.doThrow(FranchiseException.notFound("Agent not found: m9")).when(useCase).removeAgentAsAdmin(TENANT, USER, "f1", "m9");

        mvc.perform(post("/api/v1/franchise/admin/f1/agents").contentType(MediaType.APPLICATION_JSON)
                .content("{\"requestObject\":{\"applicationCode\":\"MATRIMONY\",\"fullName\":\"Asha\",\"email\":\"a@x.co\",\"phone\":\"98\"}}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.responseObject.employeeId").value("m1"));
        verify(useCase).addAgentAsAdmin(TENANT, USER, "f1", new AddAgentCommand("MATRIMONY", "Asha", "a@x.co", "98"));
        verify(useCase, org.mockito.Mockito.never()).addAgent(any(), any(), any(), any());

        mvc.perform(delete("/api/v1/franchise/admin/f1/agents/m1")).andExpect(status().isOk()).andExpect(jsonPath("$.message").value("Agent removed"));
        mvc.perform(delete("/api/v1/franchise/admin/f1/agents/m9")).andExpect(status().isNotFound());
        verify(useCase).removeAgentAsAdmin(TENANT, USER, "f1", "m1");
    }

    @Test
    void businessFailuresMapToTheirStatusAndAnOutageTo503() throws Exception {
        when(useCase.agents(TENANT, USER, "nf")).thenThrow(FranchiseException.notFound("gone"));
        when(useCase.agents(TENANT, USER, "cf")).thenThrow(FranchiseException.conflict("clash"));
        when(useCase.agents(TENANT, USER, "fb")).thenThrow(FranchiseException.forbidden("no"));
        when(useCase.agents(TENANT, USER, "iv")).thenThrow(FranchiseException.invalid("bad"));
        when(useCase.agents(TENANT, USER, "dn")).thenThrow(new DownstreamUnavailableException("uam-service", DownstreamUnavailableException.Reason.TIMEOUT, null));
        when(useCase.agents(TENANT, USER, "boom")).thenThrow(new IllegalStateException("secret internals"));

        mvc.perform(get("/api/v1/franchise/nf/agents")).andExpect(status().isNotFound()).andExpect(jsonPath("$.errorCode").value("NOT_FOUND"));
        mvc.perform(get("/api/v1/franchise/cf/agents")).andExpect(status().isConflict()).andExpect(jsonPath("$.message").value("clash"));
        mvc.perform(get("/api/v1/franchise/fb/agents")).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/franchise/iv/agents")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/franchise/dn/agents")).andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.errorCode").value("DOWNSTREAM_UNAVAILABLE"));
        mvc.perform(get("/api/v1/franchise/boom/agents")).andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value("An unexpected error occurred. Please try again later."));
        mvc.perform(post("/api/v1/franchise/f1/agents").contentType(MediaType.TEXT_PLAIN).content("x")).andExpect(status().isUnsupportedMediaType());
        mvc.perform(put("/api/v1/franchise/f1/agents")).andExpect(status().isMethodNotAllowed());
    }
}
