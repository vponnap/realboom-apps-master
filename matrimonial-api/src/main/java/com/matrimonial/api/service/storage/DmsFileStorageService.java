package com.matrimonial.api.service.storage;

import com.matrimonial.api.domain.MediaRecord;
import com.matrimonial.api.domain.MediaSummary;
import com.matrimonial.api.repository.MediaRecordStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * File storage on Rider_DMS. The bytes (photos, message attachments) are held, scanned and retained by DMS; this app keeps
 * one {@link MediaRecord} per file for what is its own business: the owner, the type, and ops photo verification. The
 * file's reference is the record id, so ids already stored on profiles and messages keep working. Files saved before the
 * move still carry their bytes in the record and are served from there until {@link LegacyMediaMigrator} moves them.
 */
@Service
public class DmsFileStorageService implements FileStorageService {

    private static final Logger log = LoggerFactory.getLogger(DmsFileStorageService.class);

    private final MediaRecordStore records;
    private final DmsClient dms;

    public DmsFileStorageService(MediaRecordStore records, DmsClient dms) {
        this.records = records;
        this.dms = dms;
    }

    @Override
    public String store(byte[] content, String contentType, String ownerId) {
        return store(content, contentType, ownerId, null);
    }

    @Override
    public String store(byte[] content, String contentType, String ownerId, DmsUploadPurpose purpose) {
        DmsClient.Uploaded uploaded = dms.upload(ownerId, StorageConstants.UPLOAD_FILE_BASE_NAME + extensionOf(contentType), contentType, content, purpose);
        try {
            return records.create(MediaRecord.builder().ownerId(ownerId).contentType(contentType).sizeBytes(content.length)
                    .dmsDocumentId(uploaded.documentId()).dmsObjectKey(uploaded.objectKey()).createdAt(Instant.now()).build()).getId();
        } catch (RuntimeException e) {
            deleteQuietly(uploaded.documentId(), ownerId);   // do not leave a file nobody can reach
            throw e;
        }
    }

    @Override
    public Optional<StoredFile> retrieve(String fileRef) {
        return records.findById(fileRef).flatMap(record -> {
            byte[] bytes = record.getDmsObjectKey() != null ? downloadFromDms(record) : record.getLegacyContent();
            if (bytes == null && record.getDmsObjectKey() != null) {
                return Optional.<StoredFile>empty();
            }
            return Optional.of(StoredFile.builder().content(bytes == null ? new byte[0] : bytes).contentType(record.getContentType()).build());
        });
    }

    /**
     * Downloads a stored file. A record saved with a key that DMS no longer serves (it used to be rebuilt as
     * {@code category/owner/file}, but DMS prefixes the organization and document type) is looked up again by its DMS document id,
     * so files uploaded under the old key still open. Null when DMS has no such file.
     */
    private byte[] downloadFromDms(MediaRecord record) {
        try {
            return dms.download(record.getDmsObjectKey(), record.getOwnerId());
        } catch (WebClientResponseException.NotFound notFound) {
            if (record.getDmsDocumentId() == null) {
                return null;
            }
            try {
                String currentKey = dms.describe(record.getDmsDocumentId()).objectKey();
                return currentKey == null || currentKey.equals(record.getDmsObjectKey()) ? null : dms.download(currentKey, record.getOwnerId());
            } catch (WebClientResponseException.NotFound stillMissing) {
                return null;
            }
        }
    }

    @Override
    public void delete(String fileRef) {
        records.findById(fileRef).ifPresent(record -> {
            if (record.getDmsDocumentId() != null) {
                deleteQuietly(record.getDmsDocumentId(), record.getOwnerId());
            }
            records.deleteById(fileRef);
        });
    }

    @Override
    public List<MediaSummary> listUnverified() {
        return records.listUnverified();
    }

    @Override
    public Page<MediaSummary> listUnverified(Pageable pageable) {
        return records.listUnverified(pageable);
    }

    @Override
    public void markVerified(String fileRef, String reviewerUserId) {
        records.markVerified(fileRef, reviewerUserId);
    }

    @Override
    public boolean hasAnyVerifiedPhoto(List<String> photoIds) {
        return records.anyVerified(photoIds);
    }

    @Override
    public String adopt(String dmsDocumentId, String ownerId, boolean verified) {
        DmsClient.Described document = dms.describe(dmsDocumentId);
        String scan = document.scanStatus() == null ? "" : document.scanStatus().toUpperCase();
        if (!scan.equals(StorageConstants.SCAN_CLEAN) && !scan.equals(StorageConstants.SCAN_SKIPPED)) {
            throw new IllegalArgumentException("The file did not pass the document store's scan (" + document.scanStatus() + ")");
        }
        if (document.contentType() == null || !document.contentType().toLowerCase().startsWith(StorageConstants.IMAGE_CONTENT_TYPE_PREFIX)) {
            throw new IllegalArgumentException("Only an image can be used as a profile photo");
        }
        Instant now = Instant.now();
        return records.create(MediaRecord.builder().ownerId(ownerId).contentType(document.contentType()).sizeBytes(document.sizeBytes())
                .dmsDocumentId(document.documentId()).dmsObjectKey(document.objectKey()).verified(verified)
                .verifiedAt(verified ? now : null).verifiedByUserId(verified ? StorageConstants.ADOPTED_VERIFIER : null).createdAt(now).build()).getId();
    }

    static String extensionOf(String contentType) {
        String type = contentType == null ? "" : contentType.toLowerCase().split(";")[0].trim();
        return StorageConstants.EXTENSIONS.getOrDefault(type, StorageConstants.DEFAULT_EXTENSION);
    }

    /** A DMS-side delete can be refused (retention, legal hold) or fail; the record is removed regardless, so log and go on. */
    private void deleteQuietly(String documentId, String ownerId) {
        try {
            dms.delete(documentId, ownerId);
        } catch (RuntimeException e) {
            log.warn("dms.delete.failed document={} reason={}", documentId, e.getClass().getSimpleName());
        }
    }
}
