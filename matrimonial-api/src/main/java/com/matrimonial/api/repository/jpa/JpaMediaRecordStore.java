package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.MediaRecord;
import com.matrimonial.api.domain.MediaSummary;
import com.matrimonial.api.repository.MediaRecordStore;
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
@Profile({"mysql", "postgresql"})
@RequiredArgsConstructor
public class JpaMediaRecordStore implements MediaRecordStore {

    private final SpringDataMediaJpaRepository repository;

    @Override
    public MediaRecord create(MediaRecord record) {
        return toRecord(repository.save(MediaEntity.builder()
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
        repository.findById(id).ifPresent(entity -> {
            entity.setVerified(true);
            entity.setVerifiedAt(Instant.now());
            entity.setVerifiedByUserId(reviewerUserId);
            repository.save(entity);
        });
    }

    @Override
    public boolean anyVerified(List<String> ids) {
        return ids != null && !ids.isEmpty() && repository.findAllById(ids).stream().anyMatch(MediaEntity::isVerified);
    }

    @Override
    public List<MediaRecord> findLegacy(int limit) {
        return repository.findByDmsDocumentIdIsNull(PageRequest.of(0, limit)).stream().map(this::toRecord).toList();
    }

    @Override
    public void markMigrated(String id, String dmsDocumentId, String dmsObjectKey) {
        repository.findById(id).ifPresent(entity -> {
            entity.setDmsDocumentId(dmsDocumentId);
            entity.setDmsObjectKey(dmsObjectKey);
            entity.setContent(null);
            repository.save(entity);
        });
    }

    private MediaRecord toRecord(MediaEntity entity) {
        return MediaRecord.builder().id(entity.getId()).ownerId(entity.getOwnerId()).contentType(entity.getContentType())
                .sizeBytes(entity.getSizeBytes()).dmsDocumentId(entity.getDmsDocumentId()).dmsObjectKey(entity.getDmsObjectKey())
                .legacyContent(entity.getContent()).verified(entity.isVerified()).verifiedAt(entity.getVerifiedAt())
                .verifiedByUserId(entity.getVerifiedByUserId()).createdAt(entity.getCreatedAt()).build();
    }

    private MediaSummary toSummary(MediaEntity entity) {
        return MediaSummary.builder().id(entity.getId()).ownerId(entity.getOwnerId()).contentType(entity.getContentType())
                .sizeBytes(entity.getSizeBytes()).verified(entity.isVerified()).verifiedAt(entity.getVerifiedAt())
                .verifiedByUserId(entity.getVerifiedByUserId()).createdAt(entity.getCreatedAt()).build();
    }
}
