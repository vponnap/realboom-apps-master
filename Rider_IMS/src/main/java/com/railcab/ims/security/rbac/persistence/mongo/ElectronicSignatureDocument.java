package com.railcab.ims.security.rbac.persistence.mongo;

import java.time.Instant;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * MongoDB-specific persistence shape for {@link com.railcab.ims.security.rbac.ElectronicSignature}.
 * Mapped to/from the domain class by {@code ElectronicSignatureMongoRepositoryAdapter}.
 */
@Document(collection = "electronic_signatures")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ElectronicSignatureDocument {

    @Id
    private String id;

    private String actorId;
    private String printedName;
    private String actionMeaning;
    private String subjectType;
    private String subjectId;
    private Instant signedAt;
    private String recordHash;
}
