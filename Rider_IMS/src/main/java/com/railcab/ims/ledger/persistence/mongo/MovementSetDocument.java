package com.railcab.ims.ledger.persistence.mongo;

import java.time.Instant;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Document(collection = "movement_sets")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MovementSetDocument {

    @Id
    private String id;

    @Indexed(unique = true)
    private String idempotencyKey;

    private Instant postedAt;
    private String actorId;
    private String reversalOfSetId;
}
