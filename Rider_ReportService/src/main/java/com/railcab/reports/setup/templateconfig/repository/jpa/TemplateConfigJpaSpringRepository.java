package com.railcab.reports.setup.templateconfig.repository.jpa;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.setup.templateconfig.persistence.jpa.TemplateConfigEntity;

public interface TemplateConfigJpaSpringRepository extends JpaRepository<TemplateConfigEntity, String> {

    Optional<TemplateConfigEntity> findByIdAndIsDeleted(String id, Boolean isDeleted);

    List<TemplateConfigEntity> findByIsDeleted(Boolean isDeleted);

    Optional<TemplateConfigEntity> findByProductNameAndTemplateNameAndReportFormatAndIsDeleted(String productName,
            String templateName, ReportFormatEnum reportFormat, Boolean isDeleted);

    Optional<TemplateConfigEntity> findByProductNameAndReportFormatAndIsDeleted(String productName,
            ReportFormatEnum reportFormat, Boolean isDeleted);

    /** The product's default (STYLE) template for a format; HTML templates of the same format are left out. */
    Optional<TemplateConfigEntity> findByProductNameAndReportFormatAndTemplateKindAndIsDeleted(String productName,
            ReportFormatEnum reportFormat, com.railcab.reports.setup.templateconfig.model.TemplateKind templateKind,
            Boolean isDeleted);

    List<TemplateConfigEntity> findByProductNameAndIsDeletedAndActive(String productName, Boolean isDeleted,
            Boolean active);

    Optional<TemplateConfigEntity> findByTemplateCode(String templateCode);

    Optional<TemplateConfigEntity> findByTemplateCodeAndIsDeleted(String templateCode, Boolean isDeleted);
}
