package com.rider.onboardingservice.service;

import com.rider.onboardingservice.integration.dms.DmsConstants;
import com.rider.onboardingservice.domain.OnboardingSubmissionEntity;
import com.rider.onboardingservice.domain.SubmissionStatus;
import com.rider.onboardingservice.dto.DocumentRef;
import com.rider.onboardingservice.dto.DocumentUploadResponse;
import com.rider.onboardingservice.dto.FieldType;
import com.rider.onboardingservice.dto.OnboardingSchemaDefinition;
import com.rider.onboardingservice.dto.SchemaField;
import com.rider.onboardingservice.exception.BadGatewayException;
import com.rider.onboardingservice.exception.ConflictException;
import com.rider.onboardingservice.exception.NotFoundException;
import com.rider.onboardingservice.exception.OnboardingException;
import com.rider.onboardingservice.integration.dms.DmsClient;
import com.rider.onboardingservice.integration.dms.dto.DmsDocument;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.rider.onboardingservice.config.DmsProperties;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Onboarding documents (Aadhaar, licence, RC, ...) live in Rider_DMS, never in this service's
 * database. An upload for a DOCUMENT field is forwarded to DMS -- filed under the field's
 * {@code documentCategory} (and, when the field names one, its DMS {@code documentType}, whose rule the file must
 * satisfy) with the submission id as the DMS owner -- and the returned DMS
 * document id becomes that field's answer, so the existing required-field validation and answer
 * patching work unchanged. Admins read the file back through {@link #download}.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class OnboardingDocumentService {

    /** Statuses in which the applicant may still (re)upload -- not while under review or approved. */
    private static final Set<SubmissionStatus> UPLOADABLE =
            EnumSet.of(SubmissionStatus.IN_PROGRESS, SubmissionStatus.NEEDS_CORRECTION,
                    SubmissionStatus.REJECTED, SubmissionStatus.ACCOUNT_CREATION_FAILED);

    private final OnboardingSubmissionService submissionService;
    private final OnboardingSchemaService schemaService;
    private final DmsClient dmsClient;
    private final DmsProperties dmsProperties;

    /** A document pulled back from DMS for an admin to view. */
    public record DocumentFile(byte[] bytes, String contentType, String fileName) {
    }

    public DocumentUploadResponse upload(String typeCode, String submissionId, String fieldKey, MultipartFile file) {
        OnboardingSubmissionEntity submission = submissionService.getById(submissionId);
        if (!submission.getTypeCode().equals(typeCode)) {
            throw new NotFoundException("No onboarding submission found with id '" + submissionId + "' for type '" + typeCode + "'.");
        }
        if (!UPLOADABLE.contains(submission.getStatus())) {
            throw new ConflictException("Documents can't be changed while the submission is " + submission.getStatus() + ".");
        }
        SchemaField field = documentFields(submission).stream()
                .filter(f -> f.getKey().equals(fieldKey))
                .findFirst()
                .orElseThrow(() -> new OnboardingException("'" + fieldKey + "' is not a document field of this form."));

        String category = StringUtils.hasText(field.getDocumentCategory()) ? field.getDocumentCategory() : OnboardingConstants.DEFAULT_DOCUMENT_CATEGORY;
        // An applicant has no session, so the organization comes from the submission (stamped at sign-up), else the platform default.
        String tenantId = StringUtils.hasText(submission.getTenantId()) ? submission.getTenantId() : dmsProperties.defaultTenantId();
        // Optional: a form authored before DMS document types existed names none, and DMS then applies the category rule.
        String documentType = StringUtils.hasText(field.getDocumentType()) ? field.getDocumentType().trim() : null;
        log.info("Forwarding applicant document to DMS (submission={}, category={}, documentType={}, organization={})",
                submissionId, category, documentType, tenantId);
        DmsDocument stored = dmsClient.upload(category, submissionId, file, submissionId, DmsConstants.APPLICANT_ROLE, tenantId,
                documentType);

        submissionService.patchAnswers(typeCode, submissionId, Map.of(fieldKey, stored.id()));
        return DocumentUploadResponse.builder()
                .fieldKey(fieldKey)
                .documentId(stored.id())
                .fileName(stored.originalFileName())
                .contentType(stored.contentType())
                .sizeBytes(stored.sizeBytes())
                .build();
    }

    /** The submission's DOCUMENT fields with what was uploaded for each (admin detail view). */
    public List<DocumentRef> describeDocuments(OnboardingSubmissionEntity submission) {
        Map<String, Object> answers = submissionService.toResponse(submission).getAnswers();
        List<DocumentRef> refs = new ArrayList<>();
        for (SchemaField field : documentFields(submission)) {
            Object answer = answers.get(field.getKey());
            String documentId = answer != null && StringUtils.hasText(answer.toString()) ? answer.toString() : null;
            DocumentRef.DocumentRefBuilder ref = DocumentRef.builder()
                    .fieldKey(field.getKey())
                    .label(field.getLabel() != null ? field.getLabel() : field.getKey())
                    .documentCategory(field.getDocumentCategory())
                    .documentType(field.getDocumentType())
                    .documentId(documentId);
            if (documentId != null) {
                try {
                    DmsDocument meta = dmsClient.metadata(documentId, submission.getId(), DmsConstants.INTERNAL_ROLE);
                    ref.fileName(meta.originalFileName()).contentType(meta.contentType()).sizeBytes(meta.sizeBytes()).stored(true);
                } catch (NotFoundException e) {
                    // The answer is not a DMS document: show the raw value as the "file name".
                    ref.fileName(documentId).stored(false);
                } catch (BadGatewayException e) {
                    // Detail still renders without file metadata (DMS hiccup); viewing will retry.
                    log.warn("Could not load DMS metadata for document {} of submission {}: {}", documentId, submission.getId(), e.getMessage());
                }
            }
            refs.add(ref.build());
        }
        return refs;
    }

    public DocumentFile download(String submissionId, String fieldKey) {
        OnboardingSubmissionEntity submission = submissionService.getById(submissionId);
        boolean isDocumentField = documentFields(submission).stream().anyMatch(f -> f.getKey().equals(fieldKey));
        Object answer = submissionService.toResponse(submission).getAnswers().get(fieldKey);
        if (!isDocumentField || answer == null || !StringUtils.hasText(answer.toString())) {
            throw new NotFoundException("No document has been uploaded for '" + fieldKey + "' on this submission.");
        }
        String documentId = answer.toString();
        DmsDocument meta = dmsClient.metadata(documentId, submissionId, DmsConstants.INTERNAL_ROLE);
        byte[] bytes = dmsClient.download(meta, submissionId, DmsConstants.INTERNAL_ROLE);
        return new DocumentFile(bytes, meta.contentType(), meta.originalFileName());
    }

    private List<SchemaField> documentFields(OnboardingSubmissionEntity submission) {
        OnboardingSchemaDefinition definition = schemaService.readDefinition(
                schemaService.getVersionOrThrow(submission.getTypeCode(), submission.getSchemaVersion()));
        List<SchemaField> fields = new ArrayList<>();
        if (definition.getSteps() != null) {
            definition.getSteps().forEach(step -> {
                if (step.getFields() != null) {
                    step.getFields().stream().filter(f -> f.getType() == FieldType.DOCUMENT).forEach(fields::add);
                }
            });
        }
        return fields;
    }
}
