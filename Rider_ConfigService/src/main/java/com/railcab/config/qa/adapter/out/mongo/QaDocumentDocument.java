package com.railcab.config.qa.adapter.out.mongo;

import java.time.Instant;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import lombok.Getter;
import lombok.Setter;

/** MongoDB form of a QA document (collection {@code config_qa_document}); the id is the document name. */
@Document(collection = "config_qa_document")
@CompoundIndex(name = "ix_qa_document_updated", def = "{'updatedAt': -1, '_id': 1}")
@Getter
@Setter
public class QaDocumentDocument {

    @Id
    private String name;
    private String title;
    private String markdown;
    private int sizeBytes;
    private Instant updatedAt;
    private String category;
    private String module;
}
