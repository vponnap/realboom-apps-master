package com.railcab.franchise.adapter.in.web;

import com.railcab.franchise.domain.named.PlanLinks;

import com.railcab.franchise.domain.named.NamedPlanKind;

import com.railcab.franchise.application.NamedPlanUseCase;

import java.util.Map;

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
import com.railcab.franchise.application.FranchisePlanUseCase;
import com.railcab.franchise.application.FranchiseUseCase;
import com.railcab.franchise.application.PackageTemplateUseCase;
import com.railcab.franchise.common.CommonRequestMapper;
import com.railcab.franchise.common.GlobalExceptionHandler;
import com.railcab.franchise.config.security.CallerDetails;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.FranchiseModels.CreateFranchiseCommand;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.commission.CommissionParty;
import com.railcab.franchise.domain.commission.CommissionPlan.PlanLine;
import com.railcab.franchise.domain.commission.ReferralRate;
import com.railcab.franchise.domain.fee.FeeTerms;
import com.railcab.franchise.domain.fee.FeeValueType;
import com.railcab.franchise.domain.fee.GstTreatment;
import com.railcab.franchise.domain.location.LocationType;
import com.railcab.franchise.domain.packages.PackageTemplate;
import com.railcab.franchise.domain.packages.PackageTemplateStore;

import jakarta.validation.Validation;

/** The package-template endpoints and the new blocks of the open-franchise request: bodies are validated and mapped, the organization comes from the token. */
class PackageTemplateControllerTest {
    private static final String TENANT = "org-a";
    private static final String USER = "admin-1";
    private static final String BASE = "/api/v1/franchise";

    private final PackageTemplateUseCase templates = mock(PackageTemplateUseCase.class);
    private final NamedPlanUseCase namedPlans = mock(NamedPlanUseCase.class);
    private final FranchiseUseCase franchises = mock(FranchiseUseCase.class);
    private MockMvc templateMvc;
    private MockMvc franchiseMvc;

    @BeforeEach
    void setUp() {
        var auth = new UsernamePasswordAuthenticationToken(USER, null, List.of());
        auth.setDetails(new CallerDetails(TENANT, false));
        SecurityContextHolder.getContext().setAuthentication(auth);
        when(namedPlans.names(eq(TENANT), any())).thenReturn(Map.of());
        when(namedPlans.names(TENANT, NamedPlanKind.COMMISSION_PLAN)).thenReturn(Map.of("GOLD", "Gold commission"));
        CommonRequestMapper mapper = new CommonRequestMapper(new ObjectMapper(), Validation.buildDefaultValidatorFactory().getValidator());
        templateMvc = MockMvcBuilders.standaloneSetup(new PackageTemplateController(templates, mapper, namedPlans)).setControllerAdvice(new GlobalExceptionHandler()).build();
        franchiseMvc = MockMvcBuilders.standaloneSetup(new FranchiseController(franchises, mock(FranchisePlanUseCase.class), mapper))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private static PackageTemplate saved() {
        return new PackageTemplate("tpl-1", TENANT, "Matrimony starter", "MATRIMONY", "d", true, new PlanLinks("STARTER_FEE", "GOLD", null), 3);
    }

    private static final String BODY = """
            {"requestObject":{"name":"Matrimony starter","applicationCode":"matrimony",
            "feePlanCode":"starter_fee","commissionPlanCode":"GOLD","referralPlanCode":"","active":false,"version":3}}""";

    @Test
    void aTemplateIsCreatedFromTheBodyWithTheOrganizationAndActorFromTheTokenAndAnswers201() throws Exception {
        when(templates.create(eq(TENANT), eq(USER), any())).thenReturn(saved());

        templateMvc.perform(post(BASE + "/package-templates").contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true)).andExpect(jsonPath("$.responseObject.id").value("tpl-1"))
                .andExpect(jsonPath("$.responseObject.version").value(3))
                .andExpect(jsonPath("$.responseObject.feePlanCode").value("STARTER_FEE"))
                .andExpect(jsonPath("$.responseObject.feePlanName").doesNotExist())
                .andExpect(jsonPath("$.responseObject.commissionPlanCode").value("GOLD"))
                .andExpect(jsonPath("$.responseObject.commissionPlanName").value("Gold commission"))
                .andExpect(jsonPath("$.responseObject.referralPlanCode").doesNotExist());

        ArgumentCaptor<PackageTemplateUseCase.Command> command = ArgumentCaptor.forClass(PackageTemplateUseCase.Command.class);
        verify(templates).create(eq(TENANT), eq(USER), command.capture());
        assertThat(command.getValue().applicationCode()).isEqualTo("matrimony");
        assertThat(command.getValue().feePlanCode()).isEqualTo("starter_fee");
        assertThat(command.getValue().commissionPlanCode()).isEqualTo("GOLD");
        assertThat(command.getValue().referralPlanCode()).isEmpty();
        assertThat(command.getValue().placeType()).isNull();
        assertThat(command.getValue().active()).isFalse();
    }

    @Test
    void aPackageForATypeOfPlaceCarriesItInTheCommandAndInTheAnswerAndOneForAnyPlaceShowsNone() throws Exception {
        PackageTemplate town = new PackageTemplate("tpl-2", TENANT, "Town package", "MATRIMONY", null, true, LocationType.TOWN, PlanLinks.NONE, 0);
        when(templates.create(eq(TENANT), eq(USER), any())).thenReturn(town, saved());
        String body = """
                {"requestObject":{"name":"Town package","applicationCode":"MATRIMONY","placeType":"town"}}""";

        templateMvc.perform(post(BASE + "/package-templates").contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.responseObject.placeType").value("TOWN"));
        templateMvc.perform(post(BASE + "/package-templates").contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.responseObject.placeType").doesNotExist());

        ArgumentCaptor<PackageTemplateUseCase.Command> command = ArgumentCaptor.forClass(PackageTemplateUseCase.Command.class);
        verify(templates, org.mockito.Mockito.times(2)).create(eq(TENANT), eq(USER), command.capture());
        assertThat(command.getAllValues().get(0).placeType()).as("passed as typed; the service checks it").isEqualTo("town");
        assertThat(command.getAllValues().get(1).placeType()).as("a body without one is for any place").isNull();
    }

    @Test
    void aTemplateIsChangedByIdAndReadAndListedWithTheFilters() throws Exception {
        when(templates.update(eq(TENANT), eq(USER), eq("tpl-1"), any())).thenReturn(saved());
        when(templates.get(TENANT, "tpl-1")).thenReturn(saved());
        when(templates.list(eq(TENANT), any(), any())).thenReturn(new Paging.Result<>(List.of(saved()), 0, 20, 1));

        templateMvc.perform(put(BASE + "/package-templates/tpl-1").contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.name").value("Matrimony starter"));
        templateMvc.perform(get(BASE + "/package-templates/tpl-1")).andExpect(status().isOk()).andExpect(jsonPath("$.responseObject.applicationCode").value("MATRIMONY"));
        templateMvc.perform(get(BASE + "/package-templates").param("applicationCode", "matrimony").param("active", "true").param("q", "start").param("size", "500"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.responseObject.totalElements").value(1))
                .andExpect(jsonPath("$.responseObject.items[0].id").value("tpl-1"));

        ArgumentCaptor<PackageTemplateStore.Filter> filter = ArgumentCaptor.forClass(PackageTemplateStore.Filter.class);
        ArgumentCaptor<Paging.Query> page = ArgumentCaptor.forClass(Paging.Query.class);
        verify(templates).list(eq(TENANT), filter.capture(), page.capture());
        assertThat(filter.getValue()).isEqualTo(new PackageTemplateStore.Filter("matrimony", true, "start"));
        assertThat(page.getValue().size()).as("the page size is capped").isEqualTo(Paging.MAX_SIZE);
    }

    @Test
    void badBodiesAreRefusedWithFieldErrorsAndDomainRefusalsKeepTheirStatus() throws Exception {
        templateMvc.perform(post(BASE + "/package-templates").contentType(MediaType.APPLICATION_JSON)
                .content("{\"requestObject\":{\"name\":\"\",\"applicationCode\":\"M\"}}")).andExpect(status().isBadRequest());
        templateMvc.perform(post(BASE + "/package-templates").contentType(MediaType.APPLICATION_JSON)
                .content(BODY.replace("\"GOLD\"", "\"" + "X".repeat(61) + "\""))).andExpect(status().isBadRequest());

        when(templates.create(eq(TENANT), eq(USER), any())).thenThrow(FranchiseException.conflict("A package named X already exists"));
        templateMvc.perform(post(BASE + "/package-templates").contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("A package named X already exists"));
        when(templates.get(TENANT, "gone")).thenThrow(FranchiseException.notFound("Package template not found: gone"));
        templateMvc.perform(get(BASE + "/package-templates/gone")).andExpect(status().isNotFound());
    }

    @Test
    void openingAFranchiseCarriesTheTemplateTheCommissionAndTheReferralOfEachApplication() throws Exception {
        franchiseMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content("""
                {"requestObject":{"ownerEmail":"o@x.co","ownerName":"Owner","applications":[
                  {"applicationCode":"MATRIMONY","templateId":"tpl-1"},
                  {"applicationCode":"RIDE","agentLimit":10,"fee":500,
                   "commission":{"lines":[{"party":"platform","basisPoints":1000},{"party":"owner","basisPoints":9000}]},
                   "referral":{"valueType":"percentage","basisPoints":100}}]}}""")).andExpect(status().isCreated());

        ArgumentCaptor<CreateFranchiseCommand> command = ArgumentCaptor.forClass(CreateFranchiseCommand.class);
        verify(franchises).create(eq(TENANT), eq(USER), command.capture());
        var matrimony = command.getValue().applications().get(0);
        assertThat(matrimony.agentLimit()).as("left to the template").isNull();
        assertThat(matrimony.fee()).isNull();
        assertThat(matrimony.packageChoice().templateId()).isEqualTo("tpl-1");
        var ride = command.getValue().applications().get(1);
        assertThat(ride.agentLimit()).isEqualTo(10);
        assertThat(ride.packageChoice().templateId()).isNull();
        assertThat(ride.packageChoice().commissionLines()).extracting(PlanLine::party).containsExactly(CommissionParty.PLATFORM, CommissionParty.OWNER);
        assertThat(ride.packageChoice().referral()).isEqualTo(ReferralRate.percentage(100));
    }

    @Test
    void anApplicationWithoutAnyChoiceHasNoPackageChoiceAndTheRefusalForAnUnsubscribedOrganizationIs409() throws Exception {
        when(franchises.create(eq(TENANT), eq(USER), any())).thenThrow(
                FranchiseException.conflict("Subscribe Acme to Matrimony first in Access management > Organizations"));

        franchiseMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content("""
                {"requestObject":{"ownerEmail":"o@x.co","ownerName":"Owner","applications":[{"applicationCode":"MATRIMONY","agentLimit":5,"fee":100}]}}"""))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Subscribe Acme to Matrimony first in Access management > Organizations"));

        ArgumentCaptor<CreateFranchiseCommand> command = ArgumentCaptor.forClass(CreateFranchiseCommand.class);
        verify(franchises).create(eq(TENANT), eq(USER), command.capture());
        assertThat(command.getValue().applications().get(0).packageChoice()).isNull();
        franchiseMvc.perform(post(BASE + "/f1/applications").contentType(MediaType.APPLICATION_JSON)
                .content("{\"requestObject\":{\"applicationCode\":\"RIDE\",\"commission\":{\"lines\":[]}}}")).andExpect(status().isBadRequest());
    }
}
