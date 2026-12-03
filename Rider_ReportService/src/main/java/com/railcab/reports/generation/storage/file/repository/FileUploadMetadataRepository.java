package com.railcab.reports.generation.storage.file.repository;

import java.util.List;
import java.util.Optional;

import com.railcab.reports.generation.storage.file.model.FileUploadMetadata;

/**
 * Store-agnostic port for {@link FileUploadMetadata} persistence. Implemented by
 * {@code FileUploadMetadataMongoRepositoryAdapter} (default) or
 * {@code FileUploadMetadataJpaRepositoryAdapter}, selected by
 * {@code railcab.reports.persistence.type} (mongo | jpa).
 *
 * <p>{@link #findAllByCommunicationChannelIn} mirrors {@code FileStorageServiceImpl.getAllReportMetadata},
 * which filters on a {@code communicationChannel} field that does not exist on the
 * {@link FileUploadMetadata} model -- both adapters preserve that (always-empty-result) behavior
 * rather than inventing a real column for a phantom field.
 */
public interface FileUploadMetadataRepository {

    FileUploadMetadata save(FileUploadMetadata metadata);

    Optional<FileUploadMetadata> findByFileName(String fileName);

    List<FileUploadMetadata> findAllByCommunicationChannelIn(List<String> channels);

    Optional<FileUploadMetadata> findByProductNameAndFileName(String productName, String fileName);

    Optional<FileUploadMetadata> findByProductName(String productName);
}
