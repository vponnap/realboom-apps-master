package com.railcab.config.qa.adapter.out.mongo;

import java.time.Instant;

import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import lombok.Getter;
import lombok.Setter;

/** MongoDB form of a QA test set (collection {@code config_qa_test_set}). Platform-wide. The name is unique. */
@Document(collection = "config_qa_test_set")
@CompoundIndex(name = "ux_qa_test_set_name", def = "{'name': 1}", unique = true)
@Getter
@Setter
public class QaTestSetDocument {

    @Id
    private String id;
    private String name;
    private String workspace;
    private String suite;
    private String tagExpression;
    private String description;
    private String createdBy;
    private Instant createdAt;
    private Instant updatedAt;
    @Version
    private Long version;
}
