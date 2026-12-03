package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.sales.MatrimonySale;
import com.matrimonial.api.domain.sales.MatrimonySaleEnums;
import com.matrimonial.api.repository.mapper.MatrimonySaleMapper;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/** Every field of a sale survives the JPA entity and the Mongo document unchanged, so no store drops the tenant or the operator. */
class MatrimonySaleEntityMapperTest {

    static MatrimonySale fullSale() {
        Instant at = Instant.parse("2026-11-09T10:15:00Z");
        return MatrimonySale.builder().id("s1").tenantId("org-a").eventId("MATRIMONY:OFFLINE_SALE:p1")
                .kind(MatrimonySaleEnums.SaleKind.ONBOARDING_FEE).source(MatrimonySaleEnums.PaymentSource.OFFLINE).referenceId("p1")
                .profileId("p1").customerUserId("u1").collectorUserId("agent-9").operatorType(MatrimonySaleEnums.OperatorType.FRANCHISE)
                .franchiseId("fr-a").agentUserId("agent-9").amount(new BigDecimal("500.00")).currency("INR")
                .occurredOn(LocalDate.of(2026, 11, 9)).status(MatrimonySaleEnums.PostingStatus.PENDING).attempts(2)
                .nextAttemptAt(at.plusSeconds(600)).lastError("down").postedAt(null).createdAt(at).updatedAt(at).version(3L).build();
    }

    @Test
    void theJpaEntityKeepsEveryField() {
        MatrimonySaleEntityMapper mapper = new MatrimonySaleEntityMapper();
        MatrimonySale sale = fullSale();

        assertThat(mapper.toDomain(mapper.toEntity(sale))).isEqualTo(sale);
        assertThat(mapper.toEntity(null)).isNull();
        assertThat(mapper.toDomain(null)).isNull();
    }

    @Test
    void theMongoDocumentKeepsEveryField() {
        MatrimonySaleMapper mapper = new MatrimonySaleMapper();
        MatrimonySale sale = fullSale();

        assertThat(mapper.toDomain(mapper.toDocument(sale))).isEqualTo(sale);
        assertThat(mapper.toDocument(null)).isNull();
        assertThat(mapper.toDomain(null)).isNull();
    }
}
