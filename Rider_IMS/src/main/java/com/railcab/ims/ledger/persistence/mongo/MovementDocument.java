package com.railcab.ims.ledger.persistence.mongo;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Document(collection = "movements")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MovementDocument {

    @Id
    private String id;

    @Indexed
    private String movementSetId;

    private Instant postedAt;
    private LocalDate effectiveDate;

    private MovementEndpointDocument source;
    private MovementEndpointDocument dest;

    private BigDecimal quantity;
    private String reasonCode;
    private String documentRef;
    private BigDecimal unitCost;
    private String currency;
    private String actorId;
    private String deviceId;
    private String reversalOf;
}
