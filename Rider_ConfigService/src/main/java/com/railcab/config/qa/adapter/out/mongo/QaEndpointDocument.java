package com.railcab.config.qa.adapter.out.mongo;

import java.time.Instant;
import java.util.List;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import lombok.Getter;
import lombok.Setter;

/**
 * MongoDB form of an API endpoint of the inventory (collection {@code config_qa_endpoint}). Platform-wide: no tenant
 * field. The unique index is the row key (method and path); the others serve the filters of the inventory table.
 */
@Document(collection = "config_qa_endpoint")
@CompoundIndex(name = "ux_qa_endpoint_key", def = "{'method': 1, 'path': 1}", unique = true)
@CompoundIndex(name = "ix_qa_endpoint_module", def = "{'module': 1, 'subModule': 1, 'path': 1}")
@CompoundIndex(name = "ix_qa_endpoint_documented", def = "{'documented': 1, 'hitCount': -1}")
@Getter
@Setter
public class QaEndpointDocument {

    @Id
    private String id;
    private String method;
    private String path;
    private String privilegeName;
    private Integer privilegeId;
    private String service;
    private String module;
    private String subModule;
    private String operation;
    private String description;
    private boolean documented;
    private long hitCount;
    private long callCount;
    private Instant lastHitAt;
    private String lastHitRunId;
    private List<String> mappedTestKeys;
    private Instant firstSeenAt;
    private Instant syncedAt;
}
