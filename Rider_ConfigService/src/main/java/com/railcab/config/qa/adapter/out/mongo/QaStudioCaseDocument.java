package com.railcab.config.qa.adapter.out.mongo;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import lombok.Getter;
import lombok.Setter;

/**
 * MongoDB form of a studio case (collection {@code config_qa_studio_case}). Platform-wide. The case number is unique; the
 * other index serves the filters of the list.
 */
@Document(collection = "config_qa_studio_case")
@CompoundIndex(name = "ux_qa_studio_case_number", def = "{'number': 1}", unique = true)
@CompoundIndex(name = "ix_qa_studio_case_module", def = "{'module': 1, 'subModule': 1}")
@CompoundIndex(name = "ix_qa_studio_case_enabled", def = "{'enabled': 1, 'number': 1}")
@Getter
@Setter
public class QaStudioCaseDocument {

    @Id
    private String id;
    private int number;
    private String name;
    private String description;
    private String module;
    private String subModule;
    private String suite;
    private boolean enabled;
    private String auth;
    private String method;
    private String path;
    private Map<String, String> query;
    private Map<String, String> headers;
    private String body;
    private List<Map<String, Object>> assertions;
    @Version
    private Long version;
    private String createdBy;
    private Instant createdAt;
    private String updatedBy;
    private Instant updatedAt;
}
