package com.railcab.reports.generation.storage.file.repository.jpa;

import java.util.List;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.reports.generation.storage.file.model.FileUploadMetadata;
import com.railcab.reports.generation.storage.file.persistence.jpa.FileUploadMetadataEntity;
import com.railcab.reports.generation.storage.file.repository.FileUploadMetadataRepository;

@Repository
@ConditionalOnProperty(prefix = "railcab.reports.persistence", name = "type", havingValue = "jpa")
public class FileUploadMetadataJpaRepositoryAdapter implements FileUploadMetadataRepository {

    private final FileUploadMetadataJpaSpringRepository springRepository;

    public FileUploadMetadataJpaRepositoryAdapter(FileUploadMetadataJpaSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public FileUploadMetadata save(FileUploadMetadata metadata) {
        return toDomain(springRepository.save(toEntity(metadata)));
    }

    @Override
    public Optional<FileUploadMetadata> findByFileName(String fileName) {
        return springRepository.findByFileName(fileName).map(this::toDomain);
    }

    @Override
    public List<FileUploadMetadata> findAllByCommunicationChannelIn(List<String> channels) {
        // communicationChannel has no corresponding column -- see interface javadoc.
        return List.of();
    }

    @Override
    public Optional<FileUploadMetadata> findByProductNameAndFileName(String productName, String fileName) {
        return springRepository.findByProductNameAndFileName(productName, fileName).map(this::toDomain);
    }

    @Override
    public Optional<FileUploadMetadata> findByProductName(String productName) {
        return springRepository.findByProductName(productName).map(this::toDomain);
    }

    private FileUploadMetadata toDomain(FileUploadMetadataEntity entity) {
        FileUploadMetadata metadata = new FileUploadMetadata();
        metadata.setId(entity.getId());
        metadata.setProductName(entity.getProductName());
        metadata.setFileName(entity.getFileName());
        metadata.setTitle(entity.getTitle());
        metadata.setVersionId(entity.getVersionId());
        metadata.setFilePath(entity.getFilePath());
        metadata.setFileStatus(entity.getFileStatus());
        metadata.setFileUploadedDate(entity.getFileUploadedDate());
        metadata.setFileUploadedTime(entity.getFileUploadedTime());
        return metadata;
    }

    private FileUploadMetadataEntity toEntity(FileUploadMetadata metadata) {
        return FileUploadMetadataEntity.builder()
                .id(metadata.getId())
                .productName(metadata.getProductName())
                .fileName(metadata.getFileName())
                .title(metadata.getTitle())
                .versionId(metadata.getVersionId())
                .filePath(metadata.getFilePath())
                .fileStatus(metadata.getFileStatus())
                .fileUploadedDate(metadata.getFileUploadedDate())
                .fileUploadedTime(metadata.getFileUploadedTime())
                .build();
    }
}
