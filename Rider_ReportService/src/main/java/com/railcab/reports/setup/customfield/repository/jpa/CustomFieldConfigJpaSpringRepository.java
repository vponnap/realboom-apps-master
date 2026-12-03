package com.railcab.reports.setup.customfield.repository.jpa;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.railcab.reports.setup.customfield.persistence.jpa.CustomFieldConfigEntity;

public interface CustomFieldConfigJpaSpringRepository extends JpaRepository<CustomFieldConfigEntity, String> {

    Optional<CustomFieldConfigEntity> findByProductName(String productName);

    Optional<CustomFieldConfigEntity> findByIdAndIsLatestAndIsDeleted(String id, Boolean isLatest, Boolean isDeleted);

    Optional<CustomFieldConfigEntity> findByProductNameAndIsLatestAndIsDeleted(String productName, Boolean isLatest,
            Boolean isDeleted);

    List<CustomFieldConfigEntity> findByIsDeletedAndIsLatest(Boolean isDeleted, Boolean isLatest);
}
