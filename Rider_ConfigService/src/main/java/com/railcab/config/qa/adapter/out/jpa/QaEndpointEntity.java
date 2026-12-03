package com.railcab.config.qa.adapter.out.jpa;

import java.time.Instant;
import java.util.List;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;

/**
 * A stored API endpoint of the inventory (table {@code config_qa_endpoint}). Platform-wide: no tenant column. The test
 * case keys that called it are a JSON column.
 */
@Entity
@Table(name = "config_qa_endpoint", uniqueConstraints = @UniqueConstraint(name = "ux_config_qa_endpoint_key",
        columnNames = {"method", "path"}))
@Getter
@Setter
public class QaEndpointEntity {

    @Id
    @Column(name = "id", length = 36, nullable = false)
    private String id;

    @Column(name = "method", length = 8, nullable = false)
    private String method;

    @Column(name = "path", length = 300, nullable = false)
    private String path;

    @Column(name = "privilege_name", length = 120)
    private String privilegeName;

    @Column(name = "privilege_id")
    private Integer privilegeId;

    @Column(name = "service", length = 60)
    private String service;

    @Column(name = "module", length = 60, nullable = false)
    private String module;

    @Column(name = "sub_module", length = 120, nullable = false)
    private String subModule;

    @Column(name = "operation", length = 10)
    private String operation;

    @Column(name = "description", length = 500)
    private String description;

    @Column(name = "documented", nullable = false)
    private boolean documented;

    @Column(name = "hit_count", nullable = false)
    private long hitCount;

    @Column(name = "call_count", nullable = false)
    private long callCount;

    @Column(name = "last_hit_at")
    private Instant lastHitAt;

    @Column(name = "last_hit_run_id", length = 36)
    private String lastHitRunId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "mapped_test_keys", nullable = false)
    private List<String> mappedTestKeys;

    @Column(name = "first_seen_at", nullable = false)
    private Instant firstSeenAt;

    @Column(name = "synced_at")
    private Instant syncedAt;
}
