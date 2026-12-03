package com.railcab.config.qa.adapter.out.jpa;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.Setter;

/** A stored studio case (table {@code config_qa_studio_case}). Platform-wide: no tenant column. Optimistic locking. */
@Entity
@Table(name = "config_qa_studio_case", uniqueConstraints = @UniqueConstraint(name = "ux_config_qa_studio_case_number",
        columnNames = "tc_number"))
@Getter
@Setter
public class QaStudioCaseEntity {

    @Id
    @Column(name = "id", length = 36, nullable = false)
    private String id;

    @Column(name = "tc_number", nullable = false)
    private int number;

    @Column(name = "name", length = 150, nullable = false)
    private String name;

    @Column(name = "description", length = 500, nullable = false)
    private String description;

    @Column(name = "module", length = 40, nullable = false)
    private String module;

    @Column(name = "sub_module", length = 100, nullable = false)
    private String subModule;

    @Column(name = "suite", length = 16, nullable = false)
    private String suite;

    @Column(name = "enabled", nullable = false)
    private boolean enabled;

    @Column(name = "auth", length = 16, nullable = false)
    private String auth;

    @Column(name = "method", length = 8, nullable = false)
    private String method;

    @Column(name = "path", length = 300, nullable = false)
    private String path;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "query", nullable = false)
    private Map<String, String> query;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "headers", nullable = false)
    private Map<String, String> headers;

    @Column(name = "body", columnDefinition = "text")
    private String body;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "assertions", nullable = false)
    private List<Map<String, Object>> assertions;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @Column(name = "created_by", length = 100, nullable = false)
    private String createdBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_by", length = 100, nullable = false)
    private String updatedBy;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
