package com.matrimonial.api.repository.jpa;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.Length;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "media")
public class MediaEntity {

    @Id
    private String id;

    @NotBlank
    private String ownerId;

    @NotBlank
    private String contentType;

    @Positive
    private long sizeBytes;

    // Plain binary column on every backend: longblob (MySQL) / bytea (PostgreSQL). @Lob would map to
    // an `oid` large object on PostgreSQL, which needs a transaction around every read.
    // Only on rows written before the move to Rider_DMS; cleared once migrated.
    @JdbcTypeCode(SqlTypes.LONGVARBINARY)
    @Column(length = Length.LONG32)
    private byte[] content;

    // Rider_DMS document id and object key (category/ownerId/storedFileName) where the bytes are kept.
    private String dmsDocumentId;

    private String dmsObjectKey;

    @NotNull
    private Instant createdAt;

    private boolean verified;
    private Instant verifiedAt;
    private String verifiedByUserId;

    @PrePersist
    void ensureId() {
        if (id == null) {
            id = UUID.randomUUID().toString();
        }
    }
}
