package com.matrimonial.api.repository.document;

import com.matrimonial.api.domain.sales.MatrimonySaleEnums;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

/** Persistence form of {@link com.matrimonial.api.domain.sales.MatrimonySaleReversal} (collection matrimony_sale_reversals). */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "matrimony_sale_reversals")
@CompoundIndex(name = "idx_matrimony_sale_reversals_status_next_attempt", def = "{'status': 1, 'nextAttemptAt': 1, 'createdAt': 1}")
public class MatrimonySaleReversalDocument {
    @Id
    private String id;

    @Indexed
    private String tenantId;

    @Indexed(unique = true)
    private String eventId;

    @Indexed
    private String saleEventId;

    private String refundId;

    private String paymentTransactionId;

    private BigDecimal amount;

    private String currency;

    private MatrimonySaleEnums.ReversalStatus status;

    private int attempts;

    private Instant nextAttemptAt;

    private String lastError;

    private Instant postedAt;

    private Instant createdAt;

    private Instant updatedAt;

    @Version
    private Long version;
}
