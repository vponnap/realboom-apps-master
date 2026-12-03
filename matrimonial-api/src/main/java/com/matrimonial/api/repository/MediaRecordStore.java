package com.matrimonial.api.repository;

import com.matrimonial.api.domain.MediaRecord;
import com.matrimonial.api.domain.MediaSummary;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;

/** Persistence of {@link MediaRecord}s (a row per stored file); the bytes themselves live in Rider_DMS. */
public interface MediaRecordStore {

    /** Saves a new record and returns it with its generated id. */
    MediaRecord create(MediaRecord record);

    Optional<MediaRecord> findById(String id);

    void deleteById(String id);

    List<MediaSummary> listUnverified();

    Page<MediaSummary> listUnverified(Pageable pageable);

    void markVerified(String id, String reviewerUserId);

    boolean anyVerified(List<String> ids);

    /** Up to {@code limit} records still holding their bytes locally (written before the move to DMS). */
    List<MediaRecord> findLegacy(int limit);

    /** Records where the bytes now live in DMS and drops the local copy. */
    void markMigrated(String id, String dmsDocumentId, String dmsObjectKey);
}
