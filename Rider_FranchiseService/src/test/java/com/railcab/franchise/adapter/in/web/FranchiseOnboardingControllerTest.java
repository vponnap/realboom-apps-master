package com.railcab.franchise.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.hamcrest.Matchers;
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
import com.railcab.franchise.application.FranchiseOnboardingUseCase;
import com.railcab.franchise.application.FranchisePlanUseCase;
import com.railcab.franchise.application.FranchiseUseCase;
import com.railcab.franchise.common.CommonRequestMapper;
import com.railcab.franchise.common.GlobalExceptionHandler;
import com.railcab.franchise.config.security.CallerDetails;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.FranchiseModels.FranchiseView;
import com.railcab.franchise.domain.onboarding.ActivationState;
import com.railcab.franchise.domain.onboarding.Agreement;
import com.railcab.franchise.domain.onboarding.AgreementDraft;
import com.railcab.franchise.domain.onboarding.AgreementRenewal;
import com.railcab.franchise.domain.onboarding.BankAccount;
import com.railcab.franchise.domain.onboarding.BankAccountDraft;
import com.railcab.franchise.domain.onboarding.KycDocument;
import com.railcab.franchise.domain.onboarding.KycDocumentDraft;
import com.railcab.franchise.domain.onboarding.KycDocumentType;
import com.railcab.franchise.domain.onboarding.MoneyAmount;
import com.railcab.franchise.domain.onboarding.OnboardingChecklist;
import com.railcab.franchise.domain.onboarding.OnboardingConstants;
import com.railcab.franchise.domain.onboarding.OnboardingIncompleteException;
import com.railcab.franchise.domain.onboarding.OnboardingStatus;
import com.railcab.franchise.domain.onboarding.OnboardingValidationException;
import com.railcab.franchise.domain.onboarding.OnboardingView;
import com.railcab.franchise.domain.onboarding.ReviewStatus;
import com.railcab.franchise.domain.onboarding.RoutingType;

import jakarta.validation.Validation;

/**
 * The onboarding endpoints: organization and caller from the token, the owner's {@code /mine/{id}/...} paths reach the owner handlers
 * (no clash with {@code /{franchiseId}/...} or the other controllers), the response shape, and failures in the standard envelope.
 */
class FranchiseOnboardingControllerTest {

    private static final String TENANT = "org-a";
    private static final String USER = "user-1";
    private static final String BASE = "/api/v1/franchise";
    private static final Instant NOW = Instant.parse("2026-11-08T10:00:00Z");

    private final FranchiseOnboardingUseCase useCase = mock(FranchiseOnboardingUseCase.class);
    private final FranchiseUseCase franchises = mock(FranchiseUseCase.class);
    private final FranchiseLegalProfileUseCase legal = mock(FranchiseLegalProfileUseCase.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        var auth = new UsernamePasswordAuthenticationToken(USER, null, List.of());
        auth.setDetails(new CallerDetails(TENANT, false));
        SecurityContextHolder.getContext().setAuthentication(auth);
        CommonRequestMapper mapper = new CommonRequestMapper(new ObjectMapper(), Validation.buildDefaultValidatorFactory().getValidator());
        // The franchise controllers together, as in the running service, so the route matching is the real one.
        mvc = MockMvcBuilders.standaloneSetup(new FranchiseController(franchises, mock(FranchisePlanUseCase.class), mapper),
                new FranchiseLegalProfileController(legal, mapper), new FranchiseOnboardingController(useCase, mapper))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private static OnboardingView view() {
        KycDocument doc = new KycDocument("d1", KycDocumentType.IDENTITY_PROOF, "ABCDE1234F", "dms-1", "pan.pdf", "application/pdf",
                ReviewStatus.SUBMITTED, null, USER, NOW, null, null);
        BankAccount bank = new BankAccount("Acme Pvt Ltd", "IN", "INR", "HDFC Bank", "50100012345678", null, "HDFC0001234", RoutingType.IFSC,
                "dms-2", "cheque.jpg", ReviewStatus.VERIFIED, null, "admin-1", NOW, 1L, NOW, USER);
        Agreement agreement = new Agreement("FA-2026-001", LocalDate.parse("2026-11-01"), LocalDate.parse("2026-11-01"),
                LocalDate.parse("2029-10-31"), AgreementRenewal.BY_NOTICE, true, new MoneyAmount("INR", new BigDecimal("50000.00")), "dms-3",
                "agreement.pdf", 1L, "admin-1", NOW);
        OnboardingChecklist checklist = OnboardingChecklist.of(null, List.of(doc), bank, agreement);
        return OnboardingView.of("f1", "RBM-00001", new ActivationState(OnboardingStatus.ONBOARDING, null, null), checklist, List.of(doc),
                bank, agreement);
    }

    private static final String DOC_BODY = """
            {"requestObject":{"type":"IDENTITY_PROOF","number":"ABCDE1234F","dmsDocumentId":"dms-1","fileName":"pan.pdf",
            "contentType":"application/pdf"}}""";

    private static final String BANK_BODY = """
            {"requestObject":{"holderName":"Acme Pvt Ltd","country":"IN","currency":"INR","bankName":"HDFC Bank",
            "accountNumber":"50100012345678","iban":null,"routingCode":"HDFC0001234","proofDmsDocumentId":"dms-2",
            "proofFileName":"cheque.jpg","version":1,"routingType":"IFSC","status":"VERIFIED","updatedAt":"x","updatedBy":"y"}}""";

    private static final String AGREEMENT_BODY = """
            {"requestObject":{"agreementNumber":"FA-2026-001","signedOn":"2026-11-01","startsOn":"2026-11-01","endsOn":"2029-10-31",
            "renewal":"BY_NOTICE","exclusiveTerritory":true,"securityDeposit":{"code":"INR","value":50000.00},
            "signedCopyDmsDocumentId":"dms-3","signedCopyFileName":"agreement.pdf","version":null}}""";

    private static final String REVIEW_BODY = """
            {"requestObject":{"decision":"REJECT","reason":"Blurred"}}""";

    @Test
    void theAdministratorGetsTheWholeReadModel() throws Exception {
        when(useCase.get(TENANT, "f1")).thenReturn(view());

        mvc.perform(get(BASE + "/f1/onboarding")).andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.responseObject.franchiseId").value("f1"))
                .andExpect(jsonPath("$.responseObject.code").value("RBM-00001"))
                .andExpect(jsonPath("$.responseObject.onboardingStatus").value("ONBOARDING"))
                .andExpect(jsonPath("$.responseObject.activatedAt").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.responseObject.checklist.legalProfile").value("MISSING"))
                .andExpect(jsonPath("$.responseObject.checklist.kyc").value("SUBMITTED"))
                .andExpect(jsonPath("$.responseObject.checklist.bankAccount").value("VERIFIED"))
                .andExpect(jsonPath("$.responseObject.checklist.agreement").value("DONE"))
                .andExpect(jsonPath("$.responseObject.canActivate").value(false))
                .andExpect(jsonPath("$.responseObject.missing[0]").value("legalProfile"))
                .andExpect(jsonPath("$.responseObject.missing[1]").value("kyc"))
                .andExpect(jsonPath("$.responseObject.kycDocuments[0].id").value("d1"))
                .andExpect(jsonPath("$.responseObject.kycDocuments[0].number").value("XXXX234F"))
                .andExpect(jsonPath("$.responseObject.kycDocuments[0].submittedAt").value("2026-11-08T10:00:00Z"))
                .andExpect(jsonPath("$.responseObject.kycDocuments[0].reviewedAt").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.responseObject.bankAccount.accountNumber").value("50100012345678"))
                .andExpect(jsonPath("$.responseObject.bankAccount.routingType").value("IFSC"))
                .andExpect(jsonPath("$.responseObject.bankAccount.version").value(1))
                .andExpect(jsonPath("$.responseObject.agreement.signedOn").value("2026-11-01"))
                .andExpect(jsonPath("$.responseObject.agreement.renewal").value("BY_NOTICE"))
                .andExpect(jsonPath("$.responseObject.agreement.securityDeposit.code").value("INR"))
                .andExpect(jsonPath("$.responseObject.agreement.securityDeposit.value").value(50000.00))
                .andExpect(jsonPath("$.responseObject.agreement.recordedBy").value("admin-1"));
    }

    @Test
    void theOwnerGetsTheMaskedShapeAndNullsWhenNothingIsSaved() throws Exception {
        OnboardingView empty = OnboardingView.of("f1", "RBM-00001", new ActivationState(OnboardingStatus.ONBOARDED, NOW, "admin-1"),
                OnboardingChecklist.of(null, List.of(), null, null), List.of(), null, null);
        when(useCase.getMine(TENANT, USER, "f1")).thenReturn(view().forOwner());
        when(useCase.getMine(TENANT, USER, "f2")).thenReturn(empty);

        mvc.perform(get(BASE + "/mine/f1/onboarding")).andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.bankAccount.accountNumber").value("XXXXXXXXXX5678"));
        mvc.perform(get(BASE + "/mine/f2/onboarding")).andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.bankAccount").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.responseObject.agreement").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.responseObject.kycDocuments").isEmpty())
                .andExpect(jsonPath("$.responseObject.activatedAt").value("2026-11-08T10:00:00Z"))
                .andExpect(jsonPath("$.responseObject.activatedBy").value("admin-1"));
    }

    @Test
    void theMinePathsReachTheOwnerHandlersAndDoNotClashWithOtherRoutes() throws Exception {
        when(useCase.getMine(TENANT, USER, "f1")).thenReturn(view());
        when(useCase.submitDocumentMine(eq(TENANT), eq(USER), eq("f1"), any())).thenReturn(view());
        when(useCase.withdrawDocumentMine(TENANT, USER, "f1", "d1")).thenReturn(view());
        when(useCase.saveBankAccountMine(eq(TENANT), eq(USER), eq("f1"), any())).thenReturn(view());
        when(franchises.listMine(TENANT, USER)).thenReturn(List.of());
        when(franchises.get(TENANT, "f1")).thenReturn(FranchiseView.of("f1", "RBM-00001", "RBM-00001", USER, "ACTIVE", List.of()));

        mvc.perform(get(BASE + "/mine/f1/onboarding")).andExpect(status().isOk());
        verify(useCase).getMine(TENANT, USER, "f1");
        mvc.perform(post(BASE + "/mine/f1/kyc-documents").contentType(MediaType.APPLICATION_JSON).content(DOC_BODY))
                .andExpect(status().isCreated());
        verify(useCase).submitDocumentMine(eq(TENANT), eq(USER), eq("f1"), any());
        mvc.perform(delete(BASE + "/mine/f1/kyc-documents/d1")).andExpect(status().isOk());
        verify(useCase).withdrawDocumentMine(TENANT, USER, "f1", "d1");
        mvc.perform(put(BASE + "/mine/f1/bank-account").contentType(MediaType.APPLICATION_JSON).content(BANK_BODY)).andExpect(status().isOk());
        verify(useCase).saveBankAccountMine(eq(TENANT), eq(USER), eq("f1"), any());

        // The existing routes still answer as before.
        mvc.perform(get(BASE + "/mine")).andExpect(status().isOk());
        verify(franchises).listMine(TENANT, USER);
        mvc.perform(get(BASE + "/f1")).andExpect(status().isOk());
        verify(franchises).get(TENANT, "f1");
        // A franchise literally called "mine" is still reachable by the administrator's paths.
        when(useCase.get(TENANT, "mine")).thenReturn(view());
        mvc.perform(get(BASE + "/mine/onboarding")).andExpect(status().isOk());
        verify(useCase).get(TENANT, "mine");
        when(useCase.reviewBankAccount(TENANT, USER, "mine", "REJECT", "Blurred")).thenReturn(view());
        mvc.perform(put(BASE + "/mine/bank-account/review").contentType(MediaType.APPLICATION_JSON).content(REVIEW_BODY))
                .andExpect(status().isOk());
        verify(useCase).reviewBankAccount(TENANT, USER, "mine", "REJECT", "Blurred");
    }

    @Test
    void theAdministratorEndpointsPassTheOrganizationActorAndPayload() throws Exception {
        when(useCase.submitDocument(eq(TENANT), eq(USER), eq("f1"), any())).thenReturn(view());
        when(useCase.reviewDocument(TENANT, USER, "f1", "d1", "REJECT", "Blurred")).thenReturn(view());
        when(useCase.saveBankAccount(eq(TENANT), eq(USER), eq("f1"), any())).thenReturn(view());
        when(useCase.recordAgreement(eq(TENANT), eq(USER), eq("f1"), any())).thenReturn(view());
        when(useCase.activate(TENANT, USER, "f1")).thenReturn(view());

        mvc.perform(post(BASE + "/f1/kyc-documents").contentType(MediaType.APPLICATION_JSON).content(DOC_BODY))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.responseObject.franchiseId").value("f1"));
        ArgumentCaptor<KycDocumentDraft> doc = ArgumentCaptor.forClass(KycDocumentDraft.class);
        verify(useCase).submitDocument(eq(TENANT), eq(USER), eq("f1"), doc.capture());
        assertThat(doc.getValue()).isEqualTo(new KycDocumentDraft("IDENTITY_PROOF", "ABCDE1234F", "dms-1", "pan.pdf", "application/pdf"));

        mvc.perform(put(BASE + "/f1/kyc-documents/d1/review").contentType(MediaType.APPLICATION_JSON).content(REVIEW_BODY))
                .andExpect(status().isOk());
        verify(useCase).reviewDocument(TENANT, USER, "f1", "d1", "REJECT", "Blurred");

        mvc.perform(put(BASE + "/f1/bank-account").contentType(MediaType.APPLICATION_JSON).content(BANK_BODY)).andExpect(status().isOk());
        ArgumentCaptor<BankAccountDraft> bank = ArgumentCaptor.forClass(BankAccountDraft.class);
        verify(useCase).saveBankAccount(eq(TENANT), eq(USER), eq("f1"), bank.capture());
        assertThat(bank.getValue().accountNumber()).isEqualTo("50100012345678");
        assertThat(bank.getValue().version()).isEqualTo(1L);

        mvc.perform(put(BASE + "/f1/agreement").contentType(MediaType.APPLICATION_JSON).content(AGREEMENT_BODY)).andExpect(status().isOk());
        ArgumentCaptor<AgreementDraft> agreement = ArgumentCaptor.forClass(AgreementDraft.class);
        verify(useCase).recordAgreement(eq(TENANT), eq(USER), eq("f1"), agreement.capture());
        assertThat(agreement.getValue().securityDeposit().value()).isEqualByComparingTo("50000");
        assertThat(agreement.getValue().securityDeposit().code()).isEqualTo("INR");
        assertThat(agreement.getValue().exclusiveTerritory()).isTrue();
        assertThat(agreement.getValue().version()).isNull();

        mvc.perform(put(BASE + "/f1/activation").contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isOk());
        mvc.perform(put(BASE + "/f1/activation")).andExpect(status().isOk());
        verify(useCase, org.mockito.Mockito.times(2)).activate(TENANT, USER, "f1");
    }

    @Test
    void aBrokenRuleIsA400WithTheKeyAsMessageAndTheField() throws Exception {
        when(useCase.saveBankAccount(eq(TENANT), eq(USER), eq("f1"), any()))
                .thenThrow(new OnboardingValidationException(OnboardingConstants.FIELD_IBAN, OnboardingConstants.INVALID_IBAN));

        mvc.perform(put(BASE + "/f1/bank-account").contentType(MediaType.APPLICATION_JSON).content(BANK_BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("franchiseOnboarding.invalidIban"))
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.responseObject[0].field").value("iban"))
                .andExpect(jsonPath("$.responseObject[0].message").value("franchiseOnboarding.invalidIban"));
    }

    @Test
    void conflictsAreA409WithTheirKeyAndAnIncompleteActivationListsWhatIsMissing() throws Exception {
        when(useCase.saveBankAccountMine(eq(TENANT), eq(USER), eq("f1"), any()))
                .thenThrow(FranchiseException.conflict(OnboardingConstants.STALE_VERSION));
        when(useCase.withdrawDocumentMine(TENANT, USER, "f1", "d1")).thenThrow(FranchiseException.conflict(OnboardingConstants.DOCUMENT_VERIFIED));
        when(useCase.activate(TENANT, USER, "f1")).thenThrow(new OnboardingIncompleteException(List.of("kyc", "agreement")));
        when(useCase.activate(TENANT, USER, "f2")).thenThrow(FranchiseException.conflict(OnboardingConstants.ALREADY_ACTIVE));

        mvc.perform(put(BASE + "/mine/f1/bank-account").contentType(MediaType.APPLICATION_JSON).content(BANK_BODY))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.message").value("franchiseOnboarding.staleVersion"));
        mvc.perform(delete(BASE + "/mine/f1/kyc-documents/d1"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.message").value("franchiseOnboarding.documentVerified"));
        mvc.perform(put(BASE + "/f1/activation")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("franchiseOnboarding.incomplete"))
                .andExpect(jsonPath("$.errorCode").value("CONFLICT"))
                .andExpect(jsonPath("$.responseObject[0]").value("kyc"))
                .andExpect(jsonPath("$.responseObject[1]").value("agreement"));
        mvc.perform(put(BASE + "/f2/activation")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("franchiseOnboarding.alreadyActive"));
    }

    @Test
    void anUnreachableFranchiseIsA404() throws Exception {
        when(useCase.getMine(TENANT, USER, "f2")).thenThrow(FranchiseException.notFound("Franchise not found: f2"));
        when(useCase.get(TENANT, "f3")).thenThrow(FranchiseException.notFound("Franchise not found: f3"));

        mvc.perform(get(BASE + "/mine/f2/onboarding")).andExpect(status().isNotFound()).andExpect(jsonPath("$.success").value(false));
        mvc.perform(get(BASE + "/f3/onboarding")).andExpect(status().isNotFound());
    }

    @Test
    void aMissingOrMalformedBodyIsA400AndNothingIsCalled() throws Exception {
        mvc.perform(post(BASE + "/f1/kyc-documents").contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isBadRequest());
        mvc.perform(put(BASE + "/f1/bank-account").contentType(MediaType.APPLICATION_JSON).content("not json")).andExpect(status().isBadRequest());
        mvc.perform(put(BASE + "/f1/agreement").contentType(MediaType.APPLICATION_JSON)
                .content("{\"requestObject\":{\"tenantId\":\"evil\"}}")).andExpect(status().isBadRequest());
        verifyNoInteractions(useCase);
    }

    @Test
    void aTokenWithoutAnOrganizationIsRefused() throws Exception {
        var auth = new UsernamePasswordAuthenticationToken(USER, null, List.of());
        auth.setDetails(new CallerDetails(null, false));
        SecurityContextHolder.getContext().setAuthentication(auth);

        mvc.perform(get(BASE + "/f1/onboarding")).andExpect(status().isBadRequest());
        mvc.perform(get(BASE + "/mine/f1/onboarding")).andExpect(status().isBadRequest());
        mvc.perform(put(BASE + "/f1/activation")).andExpect(status().isBadRequest());
        verifyNoInteractions(useCase);
    }
}
