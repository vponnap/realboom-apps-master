package com.railcab.reports.exceptions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.lang.reflect.Constructor;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.apache.catalina.connector.ClientAbortException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import com.railcab.reports.datasources.exception.ProviderMappingException;
import com.railcab.reports.datasources.exception.ReportValidationException;
import com.railcab.reports.datasources.exception.UnsupportedProviderException;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.generation.reportformats.pdf.exception.PdfRenderingException;
import com.railcab.reports.generation.reportformats.xlsx.exception.XlsxGenerationException;
import com.railcab.reports.generation.storage.exception.InvalidFileFormatException;
import com.railcab.reports.generation.storage.exception.SftpDownloadException;
import com.railcab.reports.generation.storage.exception.StorageValidationException;
import com.railcab.reports.generation.storage.exception.UnsupportedStorageProviderException;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateFieldError;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateLimitException;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateRenderException;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateValidationException;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateWarning;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateWarningCode;
import com.railcab.reports.htmltemplate.domain.TemplateKindMismatchException;
import com.railcab.reports.notification.exception.MailSendFailedException;
import com.railcab.reports.notification.exception.MailValidationException;
import com.railcab.reports.security.exception.AccessDeniedException;
import com.railcab.reports.security.exception.AuthenticationException;
import com.railcab.reports.security.exception.CryptoOperationException;
import com.railcab.reports.security.exception.InvalidEncryptedPayloadException;
import com.railcab.reports.security.exception.MissingEncryptionIndexException;
import com.railcab.reports.security.exception.ResponseEncryptionException;
import com.railcab.reports.setup.systemconfig.exception.SystemConfigurationAlreadyDeletedException;
import com.railcab.reports.setup.systemconfig.exception.SystemConfigurationDeleteException;
import com.railcab.reports.setup.systemconfig.exception.SystemConfigurationRollbackException;
import com.railcab.reports.setup.templateconfig.exception.TemplateConfigCreateException;
import com.railcab.reports.setup.templateconfig.exception.TemplateHistoryPersistenceException;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();
    private final MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/reports/x");

    /** Builds an exception of the given type through its simplest available constructor. */
    private static <T extends Throwable> T make(Class<T> type) {
        try {
            for (Class<?>[] signature : new Class<?>[][] { { String.class }, {}, { String.class, Throwable.class },
                    { String.class, String.class } }) {
                try {
                    Constructor<T> ctor = type.getDeclaredConstructor(signature);
                    ctor.setAccessible(true);
                    Object[] args = new Object[signature.length];
                    for (int i = 0; i < signature.length; i++) {
                        args[i] = signature[i] == String.class ? "detail-" + type.getSimpleName() : null;
                    }
                    return ctor.newInstance(args);
                } catch (NoSuchMethodException next) {
                    // try the next shape
                }
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        for (Constructor<?> ctor : type.getDeclaredConstructors()) {
            try {
                ctor.setAccessible(true);
                Class<?>[] params = ctor.getParameterTypes();
                Object[] args = new Object[params.length];
                for (int i = 0; i < params.length; i++) {
                    args[i] = params[i] == String.class ? "detail-" + type.getSimpleName()
                            : params[i] == int.class ? Integer.valueOf(0)
                                    : params[i] == boolean.class ? Boolean.FALSE : params[i] == long.class ? Long.valueOf(0) : null;
                }
                return type.cast(ctor.newInstance(args));
            } catch (ReflectiveOperationException next) {
                // try the next constructor
            }
        }
        throw new IllegalStateException("no usable constructor for " + type);
    }

    private static CommonResponseObject body(ResponseEntity<CommonResponseObject> response) {
        return response.getBody();
    }

    private void assertStatus(ResponseEntity<CommonResponseObject> response, HttpStatus status, String message) {
        if (status == null) {
            assertThat(response.getStatusCode().isError()).isTrue();
        } else {
            assertThat(response.getStatusCode()).isEqualTo(status);
        }
        assertThat(body(response).isSuccess()).isFalse();
        if (message != null) {
            assertThat(body(response).getMessage()).isEqualTo(message);
        }
    }

    @Test
    void malformedAndUnacceptableRequestsAreBadRequestsWithoutLeakingDetails() {
        ResponseEntity<CommonResponseObject> bad = handler.handleBadRequest(new IllegalArgumentException("secret"),
                request);
        assertStatus(bad, HttpStatus.BAD_REQUEST, null);
        assertThat(String.valueOf(bad.getBody().getResponseObject())).doesNotContain("secret");
        assertStatus(handler.handleBadRequest(mock(HttpMessageNotReadableException.class), request),
                HttpStatus.BAD_REQUEST, null);
        assertStatus(handler.handleUnsupportedMediaType(new HttpMediaTypeNotSupportedException("x"), request),
                HttpStatus.BAD_REQUEST, null);
        assertThat(handler.handleNotAcceptable(new HttpMediaTypeNotAcceptableException("x"), request).getStatusCode()
                .isError()).isTrue();
    }

    @Test
    void validationFailuresReportTheFirstFieldProblem() {
        BindingResult withError = mock(BindingResult.class);
        when(withError.getFieldErrors()).thenReturn(List.of(new FieldError("o", "name", "must not be blank")));
        MethodArgumentNotValidException invalid = mock(MethodArgumentNotValidException.class);
        when(invalid.getBindingResult()).thenReturn(withError);
        assertStatus(handler.handleValidationErrors(invalid, request), HttpStatus.BAD_REQUEST,
                "name: must not be blank");

        BindingResult empty = mock(BindingResult.class);
        when(empty.getFieldErrors()).thenReturn(List.of());
        MethodArgumentNotValidException noFields = mock(MethodArgumentNotValidException.class);
        when(noFields.getBindingResult()).thenReturn(empty);
        assertStatus(handler.handleValidationErrors(noFields, request), HttpStatus.BAD_REQUEST, null);

        @SuppressWarnings("unchecked")
        ConstraintViolation<Object> violation = mock(ConstraintViolation.class);
        when(violation.getMessage()).thenReturn("too long");
        assertStatus(handler.handleConstraintViolation(new ConstraintViolationException(Set.of(violation)), request),
                HttpStatus.BAD_REQUEST, "too long");
        assertStatus(handler.handleConstraintViolation(new ConstraintViolationException(Set.of()), request),
                HttpStatus.BAD_REQUEST, null);
    }

    @Test
    void businessErrorsMapToTheirStatusWithTheirMessage() {
        assertStatus(handler.handleConflict(make(DuplicateConfigException.class), request), HttpStatus.CONFLICT,
                "detail-DuplicateConfigException");
        assertStatus(handler.handleConflict(make(ConflictException.class), request), HttpStatus.CONFLICT, null);
        for (RuntimeException invalid : List.of(make(InvalidDataException.class), make(InvalidFileFormatException.class),
                make(ValidationException.class))) {
            assertStatus(handler.handleInvalidBusinessData(invalid, request), HttpStatus.BAD_REQUEST,
                    invalid.getMessage());
        }
        assertStatus(handler.handleNotFound(make(ResourceNotFoundException.class), request), HttpStatus.NOT_FOUND, null);
        assertStatus(handler.handleNoResourceFound(new NoResourceFoundException(HttpMethod.GET, "/x"), request),
                HttpStatus.NOT_FOUND, "Resource not found");
        assertStatus(handler.handleDataNotFound(make(DataNotFoundException.class), request), HttpStatus.NOT_FOUND,
                null);
        assertStatus(handler.handleAlreadyDeleted(make(SystemConfigurationAlreadyDeletedException.class), request), null, null);
        assertStatus(handler.handleUnsupportedStorageProvider(make(UnsupportedStorageProviderException.class), request), null, null);
        assertStatus(handler.handleEncryption(make(ResponseEncryptionException.class), request), null, null);
    }

    @Test
    void databaseAndSecurityErrorsHideInternalDetail() {
        for (Exception conflict : List.of(new DataIntegrityViolationException("sql detail"),
                new OptimisticLockingFailureException("version"))) {
            ResponseEntity<CommonResponseObject> response = handler.handleDatabaseConflict(conflict, request);
            assertStatus(response, HttpStatus.CONFLICT, null);
            assertThat(response.getBody().getMessage()).doesNotContain("sql detail");
        }
        ResponseEntity<CommonResponseObject> database = handler.handleDatabaseFailure(make(DatabaseException.class),
                request);
        assertStatus(database, HttpStatus.INTERNAL_SERVER_ERROR, null);
        assertThat(database.getBody().getMessage()).doesNotContain("detail-DatabaseException");
        assertStatus(handler.handleAuthentication(make(AuthenticationException.class), request),
                HttpStatus.UNAUTHORIZED, null);
        assertStatus(handler.handleAccessDenied(make(AccessDeniedException.class), request), HttpStatus.FORBIDDEN,
                null);
    }

    @Test
    void serverSideDomainAndUnprocessableErrorsUseTheirGroupStatus() {
        for (RuntimeException failure : List.of(make(ServiceOperationException.class), make(PdfRenderingException.class),
                make(ExternalSystemException.class), make(TemplateHistoryPersistenceException.class),
                make(SystemConfigurationDeleteException.class), make(SystemConfigurationRollbackException.class),
                make(TemplateConfigCreateException.class), make(XlsxGenerationException.class),
                make(MailSendFailedException.class), make(SftpDownloadException.class))) {
            assertStatus(handler.handleServerSide(failure, request), HttpStatus.INTERNAL_SERVER_ERROR, null);
        }
        for (RuntimeException invalid : List.of(make(MissingEncryptionIndexException.class),
                make(UnsupportedProviderException.class), make(CryptoOperationException.class),
                make(ReportValidationException.class))) {
            assertStatus(handler.handleDomainValidation(invalid, request), HttpStatus.BAD_REQUEST, null);
        }
        for (RuntimeException unprocessable : List.of(make(InvalidEncryptedPayloadException.class),
                make(ProviderMappingException.class), make(StorageValidationException.class),
                make(MailValidationException.class))) {
            ResponseEntity<CommonResponseObject> response = handler.handleUnprocessable(unprocessable, request);
            assertStatus(response, HttpStatus.UNPROCESSABLE_ENTITY, null);
        }
    }

    @Test
    void unexpectedErrorsAreAGenericInternalError() {
        ResponseEntity<CommonResponseObject> response = handler.handleGenericException(
                new IllegalStateException("stack detail"), request);

        assertStatus(response, HttpStatus.INTERNAL_SERVER_ERROR, null);
        assertThat(response.getBody().getMessage()).doesNotContain("stack detail");
    }

    @Test
    void htmlTemplateErrorsCarryStructuredDetails() {
        HtmlTemplateValidationException invalid = new HtmlTemplateValidationException(
                List.of(new HtmlTemplateFieldError("htmlBody", "bad tag")),
                List.of(new HtmlTemplateWarning(HtmlTemplateWarningCode.REMOVED_CSS_IMPORT, "removed", "@import")));
        ResponseEntity<CommonResponseObject> validation = handler.handleHtmlTemplateInvalid(invalid, request);
        assertStatus(validation, HttpStatus.BAD_REQUEST, "bad tag");
        assertThat(String.valueOf(validation.getBody().getResponseObject())).contains("htmlBody").contains("@import");

        assertStatus(handler.handleTemplateKindMismatch(new TemplateKindMismatchException("use other"), request),
                HttpStatus.BAD_REQUEST, "use other");
        ResponseEntity<CommonResponseObject> limit = handler.handleHtmlTemplateLimit(
                new HtmlTemplateLimitException(HtmlTemplateLimitException.Limit.PAGES, 10, "too many pages"), request);
        assertStatus(limit, HttpStatus.UNPROCESSABLE_ENTITY, "too many pages");
        assertThat(String.valueOf(limit.getBody().getResponseObject())).contains("PAGES").contains("10");
        assertStatus(handler.handleHtmlTemplateRender(new HtmlTemplateRenderException("busy", null, true), request),
                HttpStatus.SERVICE_UNAVAILABLE, "busy");
        assertStatus(handler.handleHtmlTemplateRender(new HtmlTemplateRenderException("failed", new Exception()),
                request), HttpStatus.INTERNAL_SERVER_ERROR, "failed");
    }

    @Test
    void clientAbortsAreSilentAndOnlyConnectionResetsAreSwallowed() throws IOException {
        handler.handleClientAbort(new ClientAbortException("gone"));
        handler.handleAsyncAbort(new AsyncRequestNotUsableException("closed"));
        handler.handleIOException(new IOException("Connection reset by peer"));

        assertThatThrownBy(() -> handler.handleIOException(new IOException("disk full")))
                .isInstanceOf(IOException.class).hasMessage("disk full");
        assertThatThrownBy(() -> handler.handleIOException(new IOException((String) null)))
                .isInstanceOf(IOException.class);
        assertThat(Map.of()).isEmpty();
    }
}
