package com.railcab.reports.setup.customfield.repository.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

import com.railcab.reports.setup.customfield.persistence.jpa.CustomFieldConfigHistoryEntity;

public interface CustomFieldConfigHistoryJpaSpringRepository extends JpaRepository<CustomFieldConfigHistoryEntity, String> {
}
