package com.rider.onboardingservice.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

/**
 * {@code definition} holds the schema's step/field tree as a raw JSON string, mapped to the
 * JSONB column via Hibernate 6's @JdbcTypeCode(SqlTypes.JSON) — no other service in this
 * repo maps a JSONB column yet, so there was no existing convention to copy. A String field
 * (rather than binding straight to OnboardingSchemaDefinition) was chosen deliberately: it
 * keeps the entity a plain persistence concern and pushes the actual Jackson
 * serialize/deserialize into OnboardingSchemaService, which already owns the ObjectMapper
 * and the validation around the definition tree — one fewer moving part (a custom Hibernate
 * UserType or JavaType for the DTO class) that could silently fail to compile/register.
 */
@Entity
@Table(name = "onboarding_schemas")
@Data
public class OnboardingSchemaEntity {

    @Id
    private String id;

    @Column(name = "type_code", nullable = false)
    private String typeCode;

    @Column(nullable = false)
    private int version;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private SchemaStatus status;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private String definition;

    @Column(name = "published_at")
    private Instant publishedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();
}
