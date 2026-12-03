package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.MediaRecord;
import com.matrimonial.api.domain.MediaSummary;
import com.matrimonial.api.repository.MediaRecordStore;
import com.matrimonial.api.repository.document.MediaDocument;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
@Profile("mongo")
@RequiredArgsConstructor
public class MongoMediaRecordStore implements MediaRecordStore {

    private final SpringDataMediaMongoRepository repository;

    @Override
    public MediaRecord create(MediaRecord record) {
        return toRecord(repository.save(MediaDocument.builder()
                .ownerId(record.getOwnerId())
                .contentType(record.getContentType())
                .sizeBytes(record.getSizeBytes())
                .content(record.getLegacyContent())
                .dmsDocumentId(record.getDmsDocumentId())
                .dmsObjectKey(record.getDmsObjectKey())
                .verified(record.isVerified())
                .verifiedAt(record.getVerifiedAt())
                .verifiedByUserId(record.getVerifiedByUserId())
                .createdAt(record.getCreatedAt() != null ? record.getCreatedAt() : Instant.now())
                .build()));
    }

    @Override
    public Optional<MediaRecord> findById(String id) {
        return repository.findById(id).map(this::toRecord);
    }

    @Override
    public void deleteById(String id) {
        repository.deleteById(id);
    }

    @Override
    public List<MediaSummary> listUnverified() {
        return repository.findByVerifiedFalse().stream().map(this::toSummary).toList();
    }

    @Override
    public Page<MediaSummary> listUnverified(Pageable pageable) {
        return repository.findByVerifiedFalse(pageable).map(this::toSummary);
    }

    @Override
    public void markVerified(String id, String reviewerUserId) {
        repository.findById(id).ifPresent(doc -> {
            doc.setVerified(true);
            doc.setVerifiedAt(Instant.now());
            doc.setVerifiedByUserId(reviewerUserId);
            repository.save(doc);
        });
    }

    @Override
    public boolean anyVerified(List<String> ids) {
        return ids != null && !ids.isEmpty() && repository.findAllById(ids).stream().anyMatch(MediaDocument::isVerified);
    }

    @Override
    public List<MediaRecord> findLegacy(int limit) {
        return repository.findByDmsDocumentIdIsNull(PageRequest.of(0, limit)).stream().map(this::toRecord).toList();
    }

    @Override
    public void markMigrated(String id, String dmsDocumentId, String dmsObjectKey) {
        repository.findById(id).ifPresent(doc -> {
            doc.setDmsDocumentId(dmsDocumentId);
            doc.setDmsObjectKey(dmsObjectKey);
            doc.setContent(null);
            repository.save(doc);
        });
    }

    private MediaRecord toRecord(MediaDocument doc) {
        return MediaRecord.builder().id(doc.getId()).ownerId(doc.getOwnerId()).contentType(doc.getContentType())
                .sizeBytes(doc.getSizeBytes()).dmsDocumentId(doc.getDmsDocumentId()).dmsObjectKey(doc.getDmsObjectKey())
                .legacyContent(doc.getContent()).verified(doc.isVerified()).verifiedAt(doc.getVerifiedAt())
                .verifiedByUserId(doc.getVerifiedByUserId()).createdAt(doc.getCreatedAt()).build();
    }

    private MediaSummary toSummary(MediaDocument doc) {
        return MediaSummary.builder().id(doc.getId()).ownerId(doc.getOwnerId()).contentType(doc.getContentType())
                .sizeBytes(doc.getSizeBytes()).verified(doc.isVerified()).verifiedAt(doc.getVerifiedAt())
                .verifiedByUserId(doc.getVerifiedByUserId()).createdAt(doc.getCreatedAt()).build();
    }
}
