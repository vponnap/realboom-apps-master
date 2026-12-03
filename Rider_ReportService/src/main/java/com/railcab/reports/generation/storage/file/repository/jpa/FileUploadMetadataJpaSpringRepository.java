package com.railcab.reports.generation.storage.file.repository.jpa;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.railcab.reports.generation.storage.file.persistence.jpa.FileUploadMetadataEntity;

public interface FileUploadMetadataJpaSpringRepository extends JpaRepository<FileUploadMetadataEntity, String> {

    Optional<FileUploadMetadataEntity> findByFileName(String fileName);

    Optional<FileUploadMetadataEntity> findByProductNameAndFileName(String productName, String fileName);

    Optional<FileUploadMetadataEntity> findByProductName(String productName);
}
