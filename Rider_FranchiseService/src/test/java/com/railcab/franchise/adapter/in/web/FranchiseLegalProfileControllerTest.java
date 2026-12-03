package com.railcab.franchise.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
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
import com.railcab.franchise.application.FranchiseLegalProfileUseCase;
import com.railcab.franchise.application.FranchisePlanUseCase;
import com.railcab.franchise.application.FranchiseUseCase;
import com.railcab.franchise.common.CommonRequestMapper;
import com.railcab.franchise.common.GlobalExceptionHandler;
import com.railcab.franchise.config.security.CallerDetails;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.FranchiseModels.FranchiseView;
import com.railcab.franchise.domain.legal.AddressKind;
import com.railcab.franchise.domain.legal.LegalEntityType;
import com.railcab.franchise.domain.legal.LegalProfile;
import com.railcab.franchise.domain.legal.LegalProfileConstants;
import com.railcab.franchise.domain.legal.LegalProfileDraft;
import com.railcab.franchise.domain.legal.LegalProfileValidationException;
import com.railcab.franchise.domain.legal.TaxIdType;

import jakarta.validation.Validation;

/**
 * The legal profile endpoints: organization and caller from the token, the owner's {@code /mine} paths reach the owner handlers
 * (no clash with {@code /{franchiseId}} or {@code /mine}), the response shape, and failures in the standard envelope.
 */
class FranchiseLegalProfileControllerTest {

    private static final String TENANT = "org-a";
    private static final String USER = "user-1";
    private static final String BASE = "/api/v1/franchise";

    private final FranchiseLegalProfileUseCase useCase = mock(FranchiseLegalProfileUseCase.class);
    private final FranchiseUseCase franchises = mock(FranchiseUseCase.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        var auth = new UsernamePasswordAuthenticationToken(USER, null, List.of());
        auth.setDetails(new CallerDetails(TENANT, false));
        SecurityContextHolder.getContext().setAuthentication(auth);
        CommonRequestMapper mapper = new CommonRequestMapper(new ObjectMapper(), Validation.buildDefaultValidatorFactory().getValidator());
        // Both controllers together, as in the running service, so the route matching is the real one.
        mvc = MockMvcBuilders.standaloneSetup(new FranchiseController(franchises, mock(FranchisePlanUseCase.class), mapper),
                new FranchiseLegalProfileController(useCase, mapper)).setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private static LegalProfile saved() {
        return new LegalProfile(LegalEntityType.PRIVATE_COMPANY, "Acme Mobility Pvt Ltd", null, "U1", "IN", true,
                List.of(new LegalProfile.TaxId(TaxIdType.PAN, "ABCDE1234F")),
                List.of(new LegalProfile.Address(AddressKind.REGISTERED, "12 MG Road", null, "Bengaluru", "Karnataka", "560001", "IN")),
                3L, Instant.parse("2026-11-08T10:00:00Z"), USER);
    }

    private static final String BODY = """
            {"requestObject":{"entityType":"PRIVATE_COMPANY","legalName":"Acme","tradingName":null,"registrationNumber":"U1",
            "registrationCountry":"IN","taxRegistered":true,"taxIds":[{"type":"PAN","value":"abcde1234f"}],
            "addresses":[{"kind":"REGISTERED","line1":"12 MG Road","line2":null,"city":"Bengaluru","region":"Karnataka",
            "postalCode":"560001","country":"IN"}],"version":3,"updatedAt":"2026-11-08T10:00:00Z","updatedBy":"someone"}}""";

    @Test
    void theAdministratorGetsAProfileWithEveryField() throws Exception {
        when(useCase.get(TENANT, "f1")).thenReturn(saved());

        mvc.perform(get(BASE + "/f1/legal-profile")).andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.responseObject.entityType").value("PRIVATE_COMPANY"))
                .andExpect(jsonPath("$.responseObject.legalName").value("Acme Mobility Pvt Ltd"))
                .andExpect(jsonPath("$.responseObject.registrationCountry").value("IN"))
                .andExpect(jsonPath("$.responseObject.taxRegistered").value(true))
                .andExpect(jsonPath("$.responseObject.taxIds[0].type").value("PAN"))
                .andExpect(jsonPath("$.responseObject.taxIds[0].value").value("ABCDE1234F"))
                .andExpect(jsonPath("$.responseObject.addresses[0].kind").value("REGISTERED"))
                .andExpect(jsonPath("$.responseObject.addresses[0].postalCode").value("560001"))
                .andExpect(jsonPath("$.responseObject.version").value(3))
                .andExpect(jsonPath("$.responseObject.updatedAt").value("2026-11-08T10:00:00Z"))
                .andExpect(jsonPath("$.responseObject.updatedBy").value(USER));
    }

    @Test
    void aFranchiseWithoutAProfileAnswersTheEmptyShapeNot404() throws Exception {
        when(useCase.get(TENANT, "f1")).thenReturn(LegalProfile.empty());

        mvc.perform(get(BASE + "/f1/legal-profile")).andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.entityType").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.responseObject.version").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.responseObject.taxIds").isEmpty())
                .andExpect(jsonPath("$.responseObject.addresses").isEmpty())
                .andExpect(jsonPath("$.responseObject.taxRegistered").value(false));
    }

    @Test
    void theAdministratorSavesWithTheOrganizationAndActorFromTheTokenIgnoringReadOnlyFields() throws Exception {
        when(useCase.update(eq(TENANT), eq(USER), eq("f1"), any())).thenReturn(saved());

        mvc.perform(put(BASE + "/f1/legal-profile").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk()).andExpect(jsonPath("$.responseObject.version").value(3));

        ArgumentCaptor<LegalProfileDraft> draft = ArgumentCaptor.forClass(LegalProfileDraft.class);
        verify(useCase).update(eq(TENANT), eq(USER), eq("f1"), draft.capture());
        assertThat(draft.getValue().version()).isEqualTo(3L);
        assertThat(draft.getValue().entityType()).isEqualTo("PRIVATE_COMPANY");
        assertThat(draft.getValue().taxIds()).singleElement().satisfies(t -> assertThat(t.value()).isEqualTo("abcde1234f"));
        assertThat(draft.getValue().addresses()).singleElement().satisfies(a -> assertThat(a.city()).isEqualTo("Bengaluru"));
        assertThat(draft.getValue().taxRegistered()).isTrue();
    }

    @Test
    void theMinePathsReachTheOwnerHandlersAndDoNotClashWithOtherRoutes() throws Exception {
        when(useCase.getMine(TENANT, USER, "f1")).thenReturn(saved());
        when(useCase.updateMine(eq(TENANT), eq(USER), eq("f1"), any())).thenReturn(saved());
        when(franchises.listMine(TENANT, USER)).thenReturn(List.of());
        when(franchises.get(TENANT, "f1")).thenReturn(FranchiseView.of("f1", "RBM-00001", "RBM-00001", USER, "ACTIVE", List.of()));

        mvc.perform(get(BASE + "/mine/f1/legal-profile")).andExpect(status().isOk()).andExpect(jsonPath("$.responseObject.version").value(3));
        verify(useCase).getMine(TENANT, USER, "f1");
        mvc.perform(put(BASE + "/mine/f1/legal-profile").contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isOk());
        verify(useCase).updateMine(eq(TENANT), eq(USER), eq("f1"), any());

        // The existing routes still answer as before.
        mvc.perform(get(BASE + "/mine")).andExpect(status().isOk());
        verify(franchises).listMine(TENANT, USER);
        mvc.perform(get(BASE + "/f1")).andExpect(status().isOk());
        verify(franchises).get(TENANT, "f1");
        // A franchise literally called "mine" is still reachable by the administrator's path.
        when(useCase.get(TENANT, "mine")).thenReturn(LegalProfile.empty());
        mvc.perform(get(BASE + "/mine/legal-profile")).andExpect(status().isOk());
        verify(useCase).get(TENANT, "mine");
    }

    @Test
    void aBrokenRuleIsA400WithTheKeyAsMessageAndTheField() throws Exception {
        when(useCase.update(eq(TENANT), eq(USER), eq("f1"), any()))
                .thenThrow(new LegalProfileValidationException("taxIds[0].value", LegalProfileConstants.INVALID_TAX_ID));

        mvc.perform(put(BASE + "/f1/legal-profile").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("legalProfile.invalidTaxId"))
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.responseObject[0].field").value("taxIds[0].value"))
                .andExpect(jsonPath("$.responseObject[0].message").value("legalProfile.invalidTaxId"));
    }

    @Test
    void aStaleVersionIsA409AndAnUnreachableFranchiseA404() throws Exception {
        when(useCase.updateMine(eq(TENANT), eq(USER), eq("f1"), any())).thenThrow(FranchiseException.conflict(LegalProfileConstants.STALE_VERSION));
        when(useCase.getMine(TENANT, USER, "f2")).thenThrow(FranchiseException.notFound("Franchise not found: f2"));

        mvc.perform(put(BASE + "/mine/f1/legal-profile").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.message").value("legalProfile.staleVersion"));
        mvc.perform(get(BASE + "/mine/f2/legal-profile")).andExpect(status().isNotFound());
    }

    @Test
    void aMissingOrMalformedBodyIsA400AndNothingIsCalled() throws Exception {
        mvc.perform(put(BASE + "/f1/legal-profile").contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isBadRequest());
        mvc.perform(put(BASE + "/f1/legal-profile").contentType(MediaType.APPLICATION_JSON).content("not json")).andExpect(status().isBadRequest());
        mvc.perform(put(BASE + "/f1/legal-profile").contentType(MediaType.APPLICATION_JSON)
                .content("{\"requestObject\":{\"tenantId\":\"evil\"}}")).andExpect(status().isBadRequest());
        verifyNoInteractions(useCase);
    }

    @Test
    void aTokenWithoutAnOrganizationIsRefused() throws Exception {
        var auth = new UsernamePasswordAuthenticationToken(USER, null, List.of());
        auth.setDetails(new CallerDetails(null, false));
        SecurityContextHolder.getContext().setAuthentication(auth);

        mvc.perform(get(BASE + "/f1/legal-profile")).andExpect(status().isBadRequest());
        mvc.perform(get(BASE + "/mine/f1/legal-profile")).andExpect(status().isBadRequest());
        verifyNoInteractions(useCase);
    }
}
