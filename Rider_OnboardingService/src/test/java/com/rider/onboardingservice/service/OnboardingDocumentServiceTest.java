package com.rider.onboardingservice.service;

import com.rider.onboardingservice.domain.OnboardingSchemaEntity;
import com.rider.onboardingservice.domain.OnboardingSubmissionEntity;
import com.rider.onboardingservice.domain.SubmissionStatus;
import com.rider.onboardingservice.dto.DocumentRef;
import com.rider.onboardingservice.dto.DocumentUploadResponse;
import com.rider.onboardingservice.dto.FieldType;
import com.rider.onboardingservice.dto.OnboardingSchemaDefinition;
import com.rider.onboardingservice.dto.SchemaField;
import com.rider.onboardingservice.dto.SchemaStep;
import com.rider.onboardingservice.dto.SubmissionResponse;
import com.rider.onboardingservice.exception.BadGatewayException;
import com.rider.onboardingservice.exception.ConflictException;
import com.rider.onboardingservice.exception.NotFoundException;
import com.rider.onboardingservice.exception.OnboardingException;
import com.rider.onboardingservice.integration.dms.DmsClient;
import com.rider.onboardingservice.integration.dms.dto.DmsDocument;
import com.rider.onboardingservice.config.DmsProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OnboardingDocumentServiceTest {

    private OnboardingSubmissionService submissions;
    private OnboardingSchemaService schemas;
    private DmsClient dms;
    private OnboardingDocumentService documents;
    private OnboardingSubmissionEntity submission;
    private final Map<String, Object> answers = new HashMap<>();
    private final MockMultipartFile file = new MockMultipartFile("file", "a.pdf", "application/pdf", new byte[] {1});

    private static SchemaField field(String key, FieldType type, String label, String category) {
        SchemaField f = new SchemaField();
        f.setKey(key);
        f.setType(type);
        f.setLabel(label);
        f.setDocumentCategory(category);
        return f;
    }

    @BeforeEach
    void setUp() {
        submissions = mock(OnboardingSubmissionService.class);
        schemas = mock(OnboardingSchemaService.class);
        dms = mock(DmsClient.class);
        documents = new OnboardingDocumentService(submissions, schemas, dms, new DmsProperties("default"));

        submission = new OnboardingSubmissionEntity();
        submission.setId("s1");
        submission.setTypeCode("DRIVER");
        submission.setSchemaVersion(1);
        submission.setStatus(SubmissionStatus.IN_PROGRESS);
        when(submissions.getById("s1")).thenReturn(submission);
        when(submissions.toResponse(submission)).thenAnswer(i -> SubmissionResponse.builder().answers(answers).build());

        SchemaStep step = new SchemaStep();
        step.setFields(new ArrayList<>(List.of(field("name", FieldType.TEXT, "Name", null),
                field("licence", FieldType.DOCUMENT, "Licence", "driving-licence"),
                field("rc", FieldType.DOCUMENT, null, null))));
        SchemaStep none = new SchemaStep();
        none.setFields(null);
        OnboardingSchemaDefinition definition = new OnboardingSchemaDefinition();
        definition.setSteps(new ArrayList<>(List.of(step, none)));
        OnboardingSchemaEntity schema = new OnboardingSchemaEntity();
        when(schemas.getVersionOrThrow("DRIVER", 1)).thenReturn(schema);
        when(schemas.readDefinition(schema)).thenReturn(definition);
    }

    private static DmsDocument doc() {
        return new DmsDocument("d1", "driving-licence", "s1", "a.pdf", "stored.pdf", "application/pdf", 9, null);
    }

    @Test
    void uploadFilesUnderTheFieldsCategoryAndStoresTheDocumentIdAsTheAnswer() {
        when(dms.upload("driving-licence", "s1", file, "s1", "APPLICANT", "default", null)).thenReturn(doc());

        DocumentUploadResponse r = documents.upload("DRIVER", "s1", "licence", file);

        assertEquals("d1", r.getDocumentId());
        assertEquals("a.pdf", r.getFileName());
        assertEquals(9, r.getSizeBytes());
        verify(submissions).patchAnswers("DRIVER", "s1", Map.of("licence", "d1"));
    }

    @Test
    void aFieldWithoutCategoryUsesTheDefaultOne() {
        when(dms.upload(OnboardingConstants.DEFAULT_DOCUMENT_CATEGORY, "s1", file, "s1", "APPLICANT", "default", null)).thenReturn(doc());
        assertEquals("d1", documents.upload("DRIVER", "s1", "rc", file).getDocumentId());
    }

    @Test
    void uploadIsRefusedForTheWrongTypeStatusOrField() {
        assertThrows(NotFoundException.class, () -> documents.upload("CUSTOMER", "s1", "licence", file));
        assertThrows(OnboardingException.class, () -> documents.upload("DRIVER", "s1", "name", file));
        submission.setStatus(SubmissionStatus.UNDER_REVIEW);
        assertThrows(ConflictException.class, () -> documents.upload("DRIVER", "s1", "licence", file));
        verify(dms, never()).upload(anyString(), anyString(), any(), anyString(), anyString(), any(), any());
    }

    @Test
    void describeListsEveryDocumentFieldWithWhatIsKnownAboutIt() {
        answers.put("licence", "d1");
        answers.put("rc", "scan.jpg");
        when(dms.metadata("d1", "s1", "INTERNAL_SERVICE")).thenReturn(doc());
        when(dms.metadata("scan.jpg", "s1", "INTERNAL_SERVICE")).thenThrow(new NotFoundException("no"));

        List<DocumentRef> refs = documents.describeDocuments(submission);

        assertEquals(2, refs.size());
        assertEquals("Licence", refs.get(0).getLabel());
        assertTrue(refs.get(0).getStored());
        assertEquals("a.pdf", refs.get(0).getFileName());
        assertEquals("rc", refs.get(1).getLabel());
        assertFalse(refs.get(1).getStored());
        assertEquals("scan.jpg", refs.get(1).getFileName());
    }

    @Test
    void describeSurvivesDmsOutageAndMissingAnswers() {
        answers.put("licence", "d1");
        when(dms.metadata(anyString(), anyString(), anyString())).thenThrow(new BadGatewayException("down"));

        List<DocumentRef> refs = documents.describeDocuments(submission);

        assertNull(refs.get(0).getStored());
        assertNull(refs.get(1).getDocumentId());
    }

    @Test
    void downloadReturnsTheBytesWithTheirMetadata() {
        answers.put("licence", "d1");
        when(dms.metadata("d1", "s1", "INTERNAL_SERVICE")).thenReturn(doc());
        when(dms.download(doc(), "s1", "INTERNAL_SERVICE")).thenReturn(new byte[] {7});

        OnboardingDocumentService.DocumentFile f = documents.download("s1", "licence");

        assertArrayEquals(new byte[] {7}, f.bytes());
        assertEquals("application/pdf", f.contentType());
        assertEquals("a.pdf", f.fileName());
    }

    @Test
    void downloadOfAnUnknownFieldOrEmptyAnswerIsNotFound() {
        answers.put("name", "Bob");
        answers.put("rc", " ");
        assertThrows(NotFoundException.class, () -> documents.download("s1", "name"));
        assertThrows(NotFoundException.class, () -> documents.download("s1", "rc"));
        assertThrows(NotFoundException.class, () -> documents.download("s1", "licence"));
    }

    @Test
    void uploadIsFiledUnderTheSubmissionsOrganizationWhenItHasOne() {
        submission.setTenantId("org-42");
        when(dms.upload("driving-licence", "s1", file, "s1", "APPLICANT", "org-42", null)).thenReturn(doc());

        assertEquals("d1", documents.upload("DRIVER", "s1", "licence", file).getDocumentId());

        verify(dms).upload("driving-licence", "s1", file, "s1", "APPLICANT", "org-42", null);
    }

    @Test
    void uploadWithoutASubmissionOrganizationUsesTheConfiguredDefaultOrganization() {
        documents = new OnboardingDocumentService(submissions, schemas, dms, new DmsProperties("default-org-id"));
        when(dms.upload("driving-licence", "s1", file, "s1", "APPLICANT", "default-org-id", null)).thenReturn(doc());

        documents.upload("DRIVER", "s1", "licence", file);

        verify(dms).upload("driving-licence", "s1", file, "s1", "APPLICANT", "default-org-id", null);
    }
    /** Replaces the DRIVER v1 form with one DOCUMENT field naming the given DMS document type. */
    private void formWithTypedField(String documentType) {
        SchemaField aadhaar = field("aadhaar", FieldType.DOCUMENT, "Aadhaar", "driver-documents");
        aadhaar.setDocumentType(documentType);
        SchemaStep step = new SchemaStep();
        step.setFields(new ArrayList<>(List.of(aadhaar)));
        OnboardingSchemaDefinition definition = new OnboardingSchemaDefinition();
        definition.setSteps(new ArrayList<>(List.of(step)));
        OnboardingSchemaEntity schema = new OnboardingSchemaEntity();
        when(schemas.getVersionOrThrow("DRIVER", 1)).thenReturn(schema);
        when(schemas.readDefinition(schema)).thenReturn(definition);
    }

    @Test
    void uploadPassesTheFieldsDocumentTypeToDmsWithItsCategory() {
        formWithTypedField(" DRIVER_AADHAAR ");
        when(dms.upload("driver-documents", "s1", file, "s1", "APPLICANT", "default", "DRIVER_AADHAAR")).thenReturn(doc());

        assertEquals("d1", documents.upload("DRIVER", "s1", "aadhaar", file).getDocumentId());

        verify(dms).upload("driver-documents", "s1", file, "s1", "APPLICANT", "default", "DRIVER_AADHAAR");
        verify(submissions).patchAnswers("DRIVER", "s1", Map.of("aadhaar", "d1"));
    }

    @Test
    void aBlankDocumentTypeIsSentAsNoneSoDmsUsesTheCategoryRule() {
        formWithTypedField("  ");
        when(dms.upload("driver-documents", "s1", file, "s1", "APPLICANT", "default", null)).thenReturn(doc());

        documents.upload("DRIVER", "s1", "aadhaar", file);

        verify(dms).upload("driver-documents", "s1", file, "s1", "APPLICANT", "default", null);
    }

    @Test
    void describeShowsEachFieldsDocumentTypeAndNoneForOldFields() {
        assertNull(documents.describeDocuments(submission).get(0).getDocumentType());

        formWithTypedField("DRIVER_AADHAAR");
        DocumentRef ref = documents.describeDocuments(submission).get(0);
        assertEquals("DRIVER_AADHAAR", ref.getDocumentType());
        assertEquals("driver-documents", ref.getDocumentCategory());
    }
}
