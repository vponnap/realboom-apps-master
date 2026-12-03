package com.rider.onboardingservice.controller;

import com.rider.onboardingservice.domain.OnboardingSchemaEntity;
import com.rider.onboardingservice.domain.OnboardingSubmissionEntity;
import com.rider.onboardingservice.domain.OnboardingTypeEntity;
import com.rider.onboardingservice.domain.SchemaStatus;
import com.rider.onboardingservice.dto.DocumentUploadResponse;
import com.rider.onboardingservice.dto.OnboardingSchemaDefinition;
import com.rider.onboardingservice.dto.OnboardingSchemaResponse;
import com.rider.onboardingservice.dto.PagedResponse;
import com.rider.onboardingservice.dto.SubmissionResponse;
import com.rider.onboardingservice.exception.BadGatewayException;
import com.rider.onboardingservice.exception.ConflictException;
import com.rider.onboardingservice.exception.GlobalExceptionHandler;
import com.rider.onboardingservice.exception.NotFoundException;
import com.rider.onboardingservice.exception.OnboardingException;
import com.rider.onboardingservice.integration.workflow.WorkflowIntegrationException;
import com.rider.onboardingservice.security.AuthPrincipal;
import com.rider.onboardingservice.service.OnboardingDocumentService;
import com.rider.onboardingservice.service.OnboardingReviewService;
import com.rider.onboardingservice.service.OnboardingSchemaService;
import com.rider.onboardingservice.service.OnboardingSubmissionService;
import com.rider.onboardingservice.service.OnboardingTypeService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** HTTP contract of every controller, with the services mocked, including how errors map to status codes. */
class ControllersWebTest {

    private OnboardingSchemaService schemas;
    private OnboardingSubmissionService submissions;
    private OnboardingDocumentService documents;
    private OnboardingReviewService reviews;
    private OnboardingTypeService types;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        schemas = mock(OnboardingSchemaService.class);
        submissions = mock(OnboardingSubmissionService.class);
        documents = mock(OnboardingDocumentService.class);
        reviews = mock(OnboardingReviewService.class);
        types = mock(OnboardingTypeService.class);
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mvc = MockMvcBuilders.standaloneSetup(
                        new OnboardingRuntimeController(schemas, submissions, documents, mock(com.rider.onboardingservice.service.SubmissionOrganizationResolver.class)),
                        new AdminOnboardingSchemaController(schemas),
                        new AdminOnboardingSubmissionController(submissions, documents),
                        new AdminOnboardingReviewController(reviews),
                        new AdminOnboardingTypeController(types),
                        new InternalWorkflowCallbackController(submissions))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setValidator(validator)
                .build();
    }

    private static final String JSON = MediaType.APPLICATION_JSON_VALUE;

    // ---- runtime (public) ----

    @Test
    void activeSchemaIsReadByUppercasedType() throws Exception {
        OnboardingSchemaEntity e = new OnboardingSchemaEntity();
        e.setTypeCode("DRIVER");
        e.setVersion(3);
        e.setStatus(SchemaStatus.PUBLISHED);
        when(schemas.getActivePublishedEntity("DRIVER")).thenReturn(e);
        when(schemas.readDefinition(e)).thenReturn(new OnboardingSchemaDefinition());

        mvc.perform(get("/api/v1/onboarding/driver/active-schema"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.version").value(3))
                .andExpect(jsonPath("$.status").value(true));
    }

    @Test
    void missingSchemaIs404() throws Exception {
        when(schemas.getActivePublishedEntity("DRIVER")).thenThrow(new NotFoundException("none"));
        mvc.perform(get("/api/v1/onboarding/driver/active-schema"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("none"));
    }

    @Test
    void submissionLifecycleEndpoints() throws Exception {
        SubmissionResponse r = SubmissionResponse.builder().id("s1").build();
        when(submissions.create("DRIVER", null)).thenReturn(r);
        when(submissions.getOwnedSubmissionResponse("DRIVER", "s1")).thenReturn(r);
        when(submissions.patchAnswers(eq("DRIVER"), eq("s1"), any())).thenReturn(r);
        when(submissions.submit("DRIVER", "s1")).thenReturn(r);

        mvc.perform(post("/api/v1/onboarding/driver/submissions").contentType(JSON).content("{\"userId\":\"x\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.id").value("s1"));
        mvc.perform(get("/api/v1/onboarding/driver/submissions/s1")).andExpect(status().isOk());
        mvc.perform(patch("/api/v1/onboarding/driver/submissions/s1").contentType(JSON).content("{\"answers\":{\"a\":\"b\"}}"))
                .andExpect(status().isOk());
        verify(submissions).patchAnswers("DRIVER", "s1", Map.of("a", "b"));
        mvc.perform(post("/api/v1/onboarding/driver/submissions/s1/submit")).andExpect(status().isOk());
    }

    @Test
    void uploadDocumentReturns201() throws Exception {
        when(documents.upload(eq("DRIVER"), eq("s1"), eq("licence"), any()))
                .thenReturn(DocumentUploadResponse.builder().documentId("d1").build());
        mvc.perform(multipart("/api/v1/onboarding/driver/submissions/s1/documents")
                        .file(new MockMultipartFile("file", "a.pdf", "application/pdf", new byte[] {1}))
                        .param("fieldKey", "licence"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.documentId").value("d1"));
    }

    @Test
    void errorsMapToTheirStatusCodes() throws Exception {
        when(submissions.submit("DRIVER", "a")).thenThrow(new ConflictException("busy"));
        when(submissions.submit("DRIVER", "b")).thenThrow(new OnboardingException("bad"));
        when(submissions.submit("DRIVER", "c")).thenThrow(new BadGatewayException("dms"));
        when(submissions.submit("DRIVER", "d")).thenThrow(new WorkflowIntegrationException("wf"));
        when(submissions.submit("DRIVER", "e")).thenThrow(new IllegalArgumentException("arg"));
        when(submissions.submit("DRIVER", "f")).thenThrow(new IllegalStateException("secret internals"));

        mvc.perform(post("/api/v1/onboarding/driver/submissions/a/submit")).andExpect(status().isConflict());
        mvc.perform(post("/api/v1/onboarding/driver/submissions/b/submit")).andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/onboarding/driver/submissions/c/submit")).andExpect(status().isBadGateway());
        mvc.perform(post("/api/v1/onboarding/driver/submissions/d/submit")).andExpect(status().isBadGateway());
        mvc.perform(post("/api/v1/onboarding/driver/submissions/e/submit")).andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/onboarding/driver/submissions/f/submit"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value("An unexpected error occurred. Please try again."));
    }

    @Test
    void malformedBodyIs400() throws Exception {
        mvc.perform(patch("/api/v1/onboarding/driver/submissions/s1").contentType(JSON).content("{nope"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Request body is missing or malformed."));
    }

    // ---- admin: schemas ----

    @Test
    void adminSchemaEndpoints() throws Exception {
        OnboardingSchemaResponse resp = OnboardingSchemaResponse.builder().typeCode("DRIVER").version(1).build();
        when(schemas.listVersions("DRIVER")).thenReturn(List.of(resp));
        when(schemas.createDraft(eq("DRIVER"), any())).thenReturn(resp);
        when(schemas.updateDraft(eq("DRIVER"), eq(1), any())).thenReturn(resp);
        when(schemas.publish("DRIVER", 1)).thenReturn(resp);
        when(schemas.republish("DRIVER", 1)).thenReturn(resp);
        String base = "/api/v1/onboarding/admin/onboarding-types/driver/schemas";

        mvc.perform(get(base)).andExpect(status().isOk()).andExpect(jsonPath("$.data[0].version").value(1));
        mvc.perform(post(base).contentType(JSON).content("{\"steps\":[]}")).andExpect(status().isCreated());
        mvc.perform(put(base + "/1").contentType(JSON).content("{\"steps\":[]}")).andExpect(status().isOk());
        mvc.perform(post(base + "/1/publish")).andExpect(status().isOk());
        mvc.perform(post(base + "/1/republish")).andExpect(status().isOk());
    }

    @Test
    void defaultSchemaExistsOnlyForBuiltInTypes() throws Exception {
        mvc.perform(get("/api/v1/onboarding/admin/onboarding-types/driver/schemas/defaults"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.steps").isNotEmpty());
        mvc.perform(get("/api/v1/onboarding/admin/onboarding-types/unknown/schemas/defaults"))
                .andExpect(status().isNotFound());
    }

    // ---- admin: submissions ----

    @Test
    void adminSubmissionListDetailRetryAndDocument() throws Exception {
        when(submissions.listSubmissions("DRIVER", "APPROVED", "bob", 1, 5)).thenReturn(
                PagedResponse.<SubmissionResponse>builder().items(List.of()).page(1).size(5).build());
        OnboardingSubmissionEntity entity = new OnboardingSubmissionEntity();
        when(submissions.getById("s1")).thenReturn(entity);
        when(submissions.toResponse(entity)).thenReturn(SubmissionResponse.builder().id("s1").build());
        when(documents.describeDocuments(entity)).thenReturn(List.of());
        when(submissions.retryProvisioning("s1")).thenReturn(SubmissionResponse.builder().id("s1").build());
        when(documents.download("s1", "licence")).thenReturn(
                new OnboardingDocumentService.DocumentFile(new byte[] {9}, "application/pdf", "a.pdf"));
        when(documents.download("s1", "rc")).thenReturn(new OnboardingDocumentService.DocumentFile(new byte[] {8}, null, null));
        String base = "/api/v1/onboarding/admin/onboarding-submissions";

        mvc.perform(get(base).param("type", "DRIVER").param("status", "APPROVED").param("q", "bob")
                        .param("page", "1").param("size", "5"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.page").value(1));
        mvc.perform(get(base + "/s1")).andExpect(status().isOk()).andExpect(jsonPath("$.data.id").value("s1"));
        mvc.perform(post(base + "/s1/retry-provisioning")).andExpect(status().isOk());
        mvc.perform(get(base + "/s1/documents/licence"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/pdf"))
                .andExpect(header().string("Content-Disposition", "inline; filename=\"a.pdf\""));
        mvc.perform(get(base + "/s1/documents/rc"))
                .andExpect(content().contentType(MediaType.APPLICATION_OCTET_STREAM))
                .andExpect(header().string("Content-Disposition", "inline; filename=\"rc\""));
        mvc.perform(get(base)).andExpect(status().isOk());
        verify(submissions).listSubmissions(isNull(), isNull(), isNull(), eq(0), eq(20));
    }

    // ---- admin: reviews ----

    @Test
    void reviewEndpointsPassTheAdminAndTheirBearerTokenOn() throws Exception {
        String base = "/api/v1/onboarding/admin/onboarding-reviews";
        AuthPrincipal admin = new AuthPrincipal("admin-1", "ADMIN");
        when(reviews.listOpenReviews("tok")).thenReturn(List.of());

        mvc.perform(get(base).header("Authorization", "Bearer tok")).andExpect(status().isOk());
        mvc.perform(post(base + "/s1/approve").requestAttr("adminPrincipal", admin).header("Authorization", "Bearer  tok "))
                .andExpect(status().isOk());
        verify(reviews).approve("s1", "admin-1", "tok");
        mvc.perform(post(base + "/s1/reject").requestAttr("adminPrincipal", admin).contentType(JSON).content("{\"reason\":\"no\"}"))
                .andExpect(status().isOk());
        verify(reviews).reject("s1", "no", "admin-1", null);
        mvc.perform(post(base + "/s1/return").contentType(JSON).content("{\"reason\":\"fix\"}").header("Authorization", "Basic x"))
                .andExpect(status().isOk());
        verify(reviews).returnForCorrection("s1", "fix", null, null);
        mvc.perform(get(base)).andExpect(status().isOk());
        verify(reviews).listOpenReviews(isNull());
    }

    // ---- admin: types ----

    @Test
    void typeEndpointsAndValidation() throws Exception {
        OnboardingTypeEntity t = new OnboardingTypeEntity();
        t.setCode("VENDOR");
        when(types.listAll()).thenReturn(List.of(t));
        when(types.create(any())).thenReturn(t);
        when(types.setWorkflowProcessKey("VENDOR", "p")).thenReturn(t);
        when(types.setRequiresReview("VENDOR", false)).thenReturn(t);
        String base = "/api/v1/onboarding/admin/onboarding-types";

        mvc.perform(get(base)).andExpect(status().isOk()).andExpect(jsonPath("$.data[0].code").value("VENDOR"));
        mvc.perform(post(base).contentType(JSON).content("{\"code\":\"vendor\",\"displayName\":\"Vendor\"}"))
                .andExpect(status().isCreated());
        mvc.perform(post(base).contentType(JSON).content("{\"code\":\"\",\"displayName\":\"\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(patch(base + "/VENDOR/workflow-process").param("processKey", "p")).andExpect(status().isOk());
        mvc.perform(patch(base + "/VENDOR/requires-review").param("value", "false")).andExpect(status().isOk());
    }

    // ---- internal callback ----

    @Test
    void workflowCallbackAppliesOnlyOnboardingDecisionsAndCleansTheReason() throws Exception {
        String url = "/api/v1/internal/workflow-callback";
        mvc.perform(post(url).contentType(JSON)
                        .content("{\"instanceId\":\"i\",\"subjectType\":\"ONBOARDING_SUBMISSION\",\"subjectId\":\"s1\",\"decision\":\"REJECTED\",\"variables\":{\"reason\":\"bad\"}}"))
                .andExpect(status().isOk());
        verify(submissions).applyWorkflowDecision("s1", "i", "REJECTED", "bad");

        mvc.perform(post(url).contentType(JSON)
                        .content("{\"instanceId\":\"i2\",\"subjectType\":\"ONBOARDING_SUBMISSION\",\"subjectId\":\"s2\",\"decision\":\"APPROVED\",\"variables\":{}}"))
                .andExpect(status().isOk());
        verify(submissions).applyWorkflowDecision("s2", "i2", "APPROVED", null);

        mvc.perform(post(url).contentType(JSON)
                        .content("{\"instanceId\":\"i3\",\"subjectType\":\"ONBOARDING_SUBMISSION\",\"subjectId\":\"s3\",\"decision\":\"APPROVED\"}"))
                .andExpect(status().isOk());
        verify(submissions).applyWorkflowDecision("s3", "i3", "APPROVED", null);

        mvc.perform(post(url).contentType(JSON).content("{\"subjectType\":\"OTHER\",\"subjectId\":\"x\",\"decision\":\"APPROVED\"}"))
                .andExpect(status().isOk());
        verify(submissions, org.mockito.Mockito.never()).applyWorkflowDecision(eq("x"), any(), any(), any());
    }
}
