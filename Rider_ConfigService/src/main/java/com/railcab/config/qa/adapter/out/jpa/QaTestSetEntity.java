package com.railcab.config.qa.adapter.out.jpa;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.Setter;

/** A stored QA test set (table {@code config_qa_test_set}). Platform-wide: no tenant column. Optimistic locking. */
@Entity
@Table(name = "config_qa_test_set",
        uniqueConstraints = @UniqueConstraint(name = "ux_config_qa_test_set_name", columnNames = "name"))
@Getter
@Setter
public class QaTestSetEntity {

    @Id
    @Column(name = "id", length = 36, nullable = false)
    private String id;

    @Column(name = "name", length = 100, nullable = false)
    private String name;

    @Column(name = "workspace", length = 8, nullable = false)
    private String workspace;

    @Column(name = "suite", length = 16, nullable = false)
    private String suite;

    @Column(name = "tag_expression", length = 300, nullable = false)
    private String tagExpression;

    @Column(name = "description", length = 500, nullable = false)
    private String description;

    @Column(name = "created_by", length = 100, nullable = false)
    private String createdBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;
}
