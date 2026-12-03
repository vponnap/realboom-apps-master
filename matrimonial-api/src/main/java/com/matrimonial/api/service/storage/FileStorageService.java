package com.matrimonial.api.service.storage;

import com.matrimonial.api.domain.MediaSummary;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;

/**
 * Sole access point for stored file bytes. MVP1 stores bytes directly in MongoDB;
 * an S3-backed implementation can replace it later with no changes to callers.
 */
public interface FileStorageService {

    String store(byte[] content, String contentType, String ownerId);

    /** Stores a file for a known upload purpose; backends that do not care about the purpose ignore it. */
    default String store(byte[] content, String contentType, String ownerId, DmsUploadPurpose purpose) {
        return store(content, contentType, ownerId);
    }

    Optional<StoredFile> retrieve(String fileRef);

    void delete(String fileRef);

    /** Ops photo-verification queue - metadata only, see MediaSummary. */
    List<MediaSummary> listUnverified();

    Page<MediaSummary> listUnverified(Pageable pageable);

    void markVerified(String fileRef, String reviewerUserId);

    /** Used for the aggregate profile-verification badge - see ProfileVerificationCalculator. */
    boolean hasAnyVerifiedPhoto(List<String> photoIds);

    /**
     * Takes a file another service already put in Rider_DMS (for example the live selfie from onboarding) as one of this
     * app's files, without copying it, and returns its reference. The file must have passed DMS's scan and be an image.
     * {@code verified} records that a reviewer elsewhere already checked it.
     */
    String adopt(String dmsDocumentId, String ownerId, boolean verified);
}
