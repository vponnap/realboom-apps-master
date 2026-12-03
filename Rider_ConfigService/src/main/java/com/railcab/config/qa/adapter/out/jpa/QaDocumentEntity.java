package com.railcab.config.qa.adapter.out.jpa;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** A stored QA document (table {@code config_qa_document}). Platform-wide: no tenant column. */
@Entity
@Table(name = "config_qa_document")
@Getter
@Setter
public class QaDocumentEntity {

    @Id
    @Column(name = "name", length = 64, nullable = false)
    private String name;

    @Column(name = "title", length = 200, nullable = false)
    private String title;

    @Column(name = "markdown", nullable = false, columnDefinition = "text")
    private String markdown;

    @Column(name = "size_bytes", nullable = false)
    private int sizeBytes;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "category", length = 8, nullable = false)
    private String category;

    @Column(name = "module", length = 60)
    private String module;
}
