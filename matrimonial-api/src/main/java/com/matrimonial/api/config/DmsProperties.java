package com.matrimonial.api.config;

import com.matrimonial.api.service.storage.DmsUploadPurpose;
import jakarta.validation.constraints.Pattern;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;

/** Where Rider_DMS is. Photos and message attachments are stored there; this app keeps only a record per file. */
@Data
@Validated
@ConfigurationProperties(prefix = "app.dms")
public class DmsProperties {

    /** Blank (no type) or 1-64 letters, digits, underscore, dot or hyphen. */
    static final String DOCUMENT_TYPE_CODE_PATTERN = "^$|^[A-Za-z0-9_.-]{1,64}$";

    /** Base URL of Rider_DMS, without the {@code /api/v1/dms} path. */
    private String baseUrl = "http://localhost:9104";

    /** Shared secret Rider_DMS expects in {@code X-Gateway-Token} (its {@code GATEWAY_FORWARD_KEY}). */
    private String gatewayToken;

    /**
     * The organization (its {@code tenantId}) this app acts for towards DMS, sent as {@code X-Tenant-Id}. DMS reads
     * document types per organization, so it must be set whenever a document type is configured below; blank sends no
     * organization, as before.
     */
    @Pattern(regexp = "^$|^[A-Za-z0-9_.-]{1,64}$", message = "must be an organization id")
    private String tenantId = "";

    /** The DMS document category files are filed under. */
    private String category = "matrimony-media";

    /** Per-call timeout in milliseconds (uploads can be large). */
    private long timeoutMs = 20000;

    /** Largest download this app will buffer, in bytes. */
    private int maxFileBytes = 26_214_400;

    /** Move files written before the DMS move into DMS once at startup. */
    private boolean migrateLegacyOnStart = false;

    /**
     * Optional DMS document type code per upload purpose ({@code app.dms.document-types.PROFILE_PHOTO=...}). A purpose with
     * no entry, or a blank one, sends no {@code documentType}, so DMS applies only the category rule as before. A code must
     * name an ACTIVE type of the same organization and category in DMS, or its uploads are refused.
     */
    private Map<DmsUploadPurpose, @Pattern(regexp = DOCUMENT_TYPE_CODE_PATTERN, message = "must be a document type code") String>
            documentTypes = new EnumMap<>(DmsUploadPurpose.class);

    /** The document type code configured for {@code purpose}, if any. */
    public Optional<String> documentTypeFor(DmsUploadPurpose purpose) {
        if (purpose == null || documentTypes == null) {
            return Optional.empty();
        }
        String code = documentTypes.get(purpose);
        return code == null || code.isBlank() ? Optional.empty() : Optional.of(code.trim());
    }
}
