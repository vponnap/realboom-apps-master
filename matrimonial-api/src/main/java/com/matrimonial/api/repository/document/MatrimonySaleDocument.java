package com.matrimonial.api.repository.document;

import com.matrimonial.api.domain.sales.MatrimonySaleEnums;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

/** Persistence form of {@link com.matrimonial.api.domain.sales.MatrimonySale} (collection matrimony_sales). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "matrimony_sales")
@CompoundIndex(name = "idx_matrimony_sales_status_next_attempt", def = "{'status': 1, 'nextAttemptAt': 1, 'createdAt': 1}")
public class MatrimonySaleDocument {
    @Id
    private String id;

    @Indexed
    private String tenantId;

    @Indexed(unique = true)
    private String eventId;

    private MatrimonySaleEnums.SaleKind kind;

    private MatrimonySaleEnums.PaymentSource source;

    private String referenceId;

    @Indexed
    private String profileId;

    private String customerUserId;

    private String collectorUserId;

    private MatrimonySaleEnums.OperatorType operatorType;

    private String franchiseId;

    private String agentUserId;

    private BigDecimal amount;

    private BigDecimal refundedAmount;

    private Instant firstSentAt;

    private String currency;

    private LocalDate occurredOn;

    private MatrimonySaleEnums.PostingStatus status;

    private int attempts;

    private Instant nextAttemptAt;

    private String lastError;

    private Instant postedAt;

    private Instant createdAt;

    private Instant updatedAt;

    @Version
    private Long version;
}
