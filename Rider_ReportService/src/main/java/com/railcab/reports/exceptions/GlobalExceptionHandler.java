package com.railcab.reports.exceptions;

import com.mongodb.DuplicateKeyException;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.datasources.exception.ProviderMappingException;
import com.railcab.reports.datasources.exception.ReportValidationException;
import com.railcab.reports.datasources.exception.UnsupportedProviderException;
import com.railcab.reports.dto.ApiError;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.notification.exception.MailSendFailedException;
import com.railcab.reports.notification.exception.MailValidationException;
import com.railcab.reports.generation.reportformats.pdf.exception.PdfRenderingException;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateLimitException;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateRenderException;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateValidationException;
import com.railcab.reports.htmltemplate.domain.TemplateKindMismatchException;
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
import com.railcab.reports.generation.storage.exception.InvalidFileFormatException;
import com.railcab.reports.generation.storage.exception.SftpDownloadException;
import com.railcab.reports.generation.storage.exception.StorageValidationException;
import com.railcab.reports.generation.storage.exception.UnsupportedStorageProviderException;
import com.railcab.reports.generation.reportformats.xlsx.exception.XlsxGenerationException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.apache.catalina.connector.ClientAbortException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.io.IOException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

    @ExceptionHandler({
            HttpMessageNotReadableException.class,
            MethodArgumentTypeMismatchException.class,
            IllegalArgumentException.class
    })
    public ResponseEntity<CommonResponseObject> handleBadRequest(Exception ex, HttpServletRequest request) {
        log.warn(ReportsConstants.LOG_BAD_REQUEST, ex.getMessage());
        return error(HttpStatus.BAD_REQUEST, "BAD_REQUEST", ReportsConstants.ERR_INVALID_REQUEST_PAYLOAD, request,
                null);
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<CommonResponseObject> handleUnsupportedMediaType(HttpMediaTypeNotSupportedException ex,
            HttpServletRequest request) {
        return error(HttpStatus.BAD_REQUEST, "UNSUPPORTED_CONTENT_TYPE", ReportsConstants.ERR_UNSUPPORTED_CONTENT_TYPE,
                request, null);
    }

    @ExceptionHandler(HttpMediaTypeNotAcceptableException.class)
    public ResponseEntity<CommonResponseObject> handleNotAcceptable(HttpMediaTypeNotAcceptableException ex,
            HttpServletRequest request) {
        return error(HttpStatus.BAD_REQUEST, "NOT_ACCEPTABLE", ReportsConstants.ERR_RESPONSE_FORMAT_NOT_SUPPORTED,
                request, null);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<CommonResponseObject> handleValidationErrors(MethodArgumentNotValidException ex,
            HttpServletRequest request) {
        String message = ex.getBindingResult().getFieldErrors().stream()
                .findFirst()
                .map(e -> e.getField() + ": " + e.getDefaultMessage())
                .orElse(ReportsConstants.ERR_VALIDATION_FAILED);
        return error(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", message, request, null);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<CommonResponseObject> handleConstraintViolation(ConstraintViolationException ex,
            HttpServletRequest request) {
        String message = ex.getConstraintViolations().stream()
                .findFirst()
                .map(v -> v.getMessage())
                .orElse(ReportsConstants.ERR_VALIDATION_FAILED);
        return error(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", message, request, null);
    }

    @ExceptionHandler({ DuplicateConfigException.class, ConflictException.class })
    public ResponseEntity<CommonResponseObject> handleConflict(RuntimeException ex, HttpServletRequest request) {
        return error(HttpStatus.CONFLICT, "CONFLICT", ex.getMessage(), request, null);
    }

    @ExceptionHandler({ InvalidDataException.class, InvalidFileFormatException.class, ValidationException.class })
    public ResponseEntity<CommonResponseObject> handleInvalidBusinessData(RuntimeException ex,
            HttpServletRequest request) {
        return error(HttpStatus.BAD_REQUEST, "INVALID_DATA", ex.getMessage(), request, null);
    }

    /** HTML template not acceptable: field errors and what the sanitiser removed, in {@code details}. */
    @ExceptionHandler(HtmlTemplateValidationException.class)
    public ResponseEntity<CommonResponseObject> handleHtmlTemplateInvalid(HtmlTemplateValidationException ex,
            HttpServletRequest request) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("fieldErrors", ex.getFieldErrors().stream()
                .map(e -> Map.of("field", e.field(), "message", e.message())).toList());
        List<Map<String, Object>> removed = ex.getRemoved().stream().map(w -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("code", w.code().name());
            item.put("message", w.message());
            item.put("detail", w.detail());
            return item;
        }).toList();
        details.put("removed", removed);
        return error(HttpStatus.BAD_REQUEST, "HTML_TEMPLATE_INVALID", ex.getMessage(), request, details);
    }

    /** A template endpoint called for the other template kind; the message names the right endpoint. */
    @ExceptionHandler(TemplateKindMismatchException.class)
    public ResponseEntity<CommonResponseObject> handleTemplateKindMismatch(TemplateKindMismatchException ex,
            HttpServletRequest request) {
        return error(HttpStatus.BAD_REQUEST, "TEMPLATE_KIND_MISMATCH", ex.getMessage(), request, null);
    }

    /** An HTML-template render limit (rows, pages, time) was reached. */
    @ExceptionHandler(HtmlTemplateLimitException.class)
    public ResponseEntity<CommonResponseObject> handleHtmlTemplateLimit(HtmlTemplateLimitException ex,
            HttpServletRequest request) {
        return error(HttpStatus.UNPROCESSABLE_ENTITY, "HTML_TEMPLATE_LIMIT", ex.getMessage(), request,
                Map.of("limit", ex.getLimit().name(), "allowed", ex.getAllowed()));
    }

    /** HTML-template rendering failed (503 when the renderer is busy); the cause is logged, never returned. */
    @ExceptionHandler(HtmlTemplateRenderException.class)
    public ResponseEntity<CommonResponseObject> handleHtmlTemplateRender(HtmlTemplateRenderException ex,
            HttpServletRequest request) {
        if (ex.isBusy()) {
            return error(HttpStatus.SERVICE_UNAVAILABLE, "HTML_TEMPLATE_RENDER_BUSY", ex.getMessage(), request, null);
        }
        log.error(ReportsConstants.LOG_UNHANDLED_EXCEPTION, ex);
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "HTML_TEMPLATE_RENDER_FAILED", ex.getMessage(), request, null);
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<CommonResponseObject> handleNotFound(ResourceNotFoundException ex,
            HttpServletRequest request) {
        return error(HttpStatus.NOT_FOUND, "NOT_FOUND", ex.getMessage(), request, null);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<CommonResponseObject> handleNoResourceFound(NoResourceFoundException ex,
            HttpServletRequest request) {
        log.warn("No resource found: {}", ex.getResourcePath());
        return error(HttpStatus.NOT_FOUND, "NOT_FOUND", "Resource not found", request, null);
    }

    @ExceptionHandler({ DuplicateKeyException.class, DataIntegrityViolationException.class,
            OptimisticLockingFailureException.class })
    public ResponseEntity<CommonResponseObject> handleDatabaseConflict(Exception ex,
            HttpServletRequest request) {
        log.warn(ReportsConstants.LOG_DATABASE_CONSTRAINT, ex);
        return error(HttpStatus.CONFLICT, "DATABASE_CONFLICT", ReportsConstants.ERR_DATABASE_CONSTRAINT_VIOLATION,
                request, null);
    }

    @ExceptionHandler(DatabaseException.class)
    public ResponseEntity<CommonResponseObject> handleDatabaseFailure(DatabaseException ex,
            HttpServletRequest request) {
        log.error(ReportsConstants.LOG_DATABASE_ERROR, ex);
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "DATABASE_ERROR", ReportsConstants.ERR_DATABASE_OPERATION_FAILED,
                request, null);
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<CommonResponseObject> handleAuthentication(AuthenticationException ex,
            HttpServletRequest request) {
        log.warn(ReportsConstants.LOG_AUTHENTICATION_FAILED);
        return error(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", ReportsConstants.ERR_UNAUTHORIZED, request, null);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<CommonResponseObject> handleAccessDenied(AccessDeniedException ex,
            HttpServletRequest request) {
        log.warn(ReportsConstants.LOG_ACCESS_DENIED);
        return error(HttpStatus.FORBIDDEN, "ACCESS_DENIED", ReportsConstants.ERR_ACCESS_DENIED, request, null);
    }

    @ExceptionHandler(ClientAbortException.class)
    public void handleClientAbort(ClientAbortException ex) {
        log.info(ReportsConstants.LOG_CLIENT_ABORTED);
    }

    @ExceptionHandler(AsyncRequestNotUsableException.class)
    public void handleAsyncAbort(AsyncRequestNotUsableException ex) {
        log.info(ReportsConstants.LOG_ASYNC_ABORTED);
    }

    @ExceptionHandler(IOException.class)
    public void handleIOException(IOException ex) throws IOException {
        if (ex.getMessage() != null && ex.getMessage().contains("Connection reset")) {
            log.info(ReportsConstants.LOG_STREAM_DISCONNECTED);
            return;
        }
        throw ex;
    }

    @ExceptionHandler({
            ServiceOperationException.class,
            PdfRenderingException.class,
            ExternalSystemException.class,
            TemplateHistoryPersistenceException.class,
            SystemConfigurationDeleteException.class,
            SystemConfigurationRollbackException.class,
            TemplateConfigCreateException.class,
            XlsxGenerationException.class,
            MailSendFailedException.class,
            SftpDownloadException.class
    })
    public ResponseEntity<CommonResponseObject> handleServerSide(RuntimeException ex,
            HttpServletRequest request) {
        log.error(ReportsConstants.LOG_UNHANDLED_EXCEPTION, ex);
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", ex.getMessage(), request, null);
    }

    @ExceptionHandler({
            MissingEncryptionIndexException.class,
            UnsupportedProviderException.class,
            CryptoOperationException.class,
            ReportValidationException.class
    })
    public ResponseEntity<CommonResponseObject> handleDomainValidation(RuntimeException ex,
            HttpServletRequest request) {
        return error(HttpStatus.BAD_REQUEST, "DOMAIN_VALIDATION_ERROR", ex.getMessage(), request, null);
    }

    @ExceptionHandler({
            InvalidEncryptedPayloadException.class,
            ProviderMappingException.class,
            StorageValidationException.class,
            MailValidationException.class
    })
    public ResponseEntity<CommonResponseObject> handleUnprocessable(RuntimeException ex,
            HttpServletRequest request) {
        return error(HttpStatus.UNPROCESSABLE_ENTITY, "UNPROCESSABLE_ENTITY", ex.getMessage(), request,
                Map.of("connectionActive", false));
    }

    @ExceptionHandler(ResponseEncryptionException.class)
    public ResponseEntity<CommonResponseObject> handleEncryption(ResponseEncryptionException ex,
            HttpServletRequest request) {
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "RESPONSE_ENCRYPTION_ERROR", ex.getMessage(), request, null);
    }

    @ExceptionHandler(UnsupportedStorageProviderException.class)
    public ResponseEntity<CommonResponseObject> handleUnsupportedStorageProvider(UnsupportedStorageProviderException ex,
            HttpServletRequest request) {
        return error(HttpStatus.BAD_REQUEST, "UNSUPPORTED_STORAGE_PROVIDER", ex.getMessage(), request, null);
    }

    @ExceptionHandler(SystemConfigurationAlreadyDeletedException.class)
    public ResponseEntity<CommonResponseObject> handleAlreadyDeleted(SystemConfigurationAlreadyDeletedException ex,
            HttpServletRequest request) {
        return error(HttpStatus.CONFLICT, "ALREADY_DELETED", ex.getMessage(), request, null);
    }

    @ExceptionHandler(DataNotFoundException.class)
    public ResponseEntity<CommonResponseObject> handleDataNotFound(DataNotFoundException ex,
            HttpServletRequest request) {
        log.warn(ReportsConstants.LOG_DATA_NOT_FOUND, ex.getMessage());
        return error(HttpStatus.NOT_FOUND, "DATA_NOT_FOUND", ex.getMessage(), request, null);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<CommonResponseObject> handleGenericException(Exception ex,
            HttpServletRequest request) {
        log.error(ReportsConstants.LOG_UNHANDLED_EXCEPTION, ex);
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", ReportsConstants.ERR_INTERNAL_SERVER_ERROR,
                request, null);
    }

    private ResponseEntity<CommonResponseObject> error(HttpStatus status,
            String code,
            String message,
            HttpServletRequest request,
            Map<String, Object> details) {
        ApiError apiError = new ApiError(code, message, request.getRequestURI(), status.value(), Instant.now(),
                details);
        return ResponseEntity.status(status).body(CommonResponseObject.buildResponse(
                false,
                message,
                apiError,
                status.value(),
                Instant.now()));
    }
}
