package com.railcab.train.commission.persistence.mongo;

import org.springframework.data.mongodb.core.index.CompoundIndex;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

import java.math.BigDecimal;
import java.time.Instant;

/** MongoDB representation of a {@code TrainClassCommission} (collection {@code train_class_commissions}). */
@Document(collection = "train_class_commissions")
@CompoundIndex(name = "uk_train_class_commissions_class_tenant", def = "{'class_code': 1, 'tenant_id': 1}", unique = true)
@Getter
@Setter
public class TrainClassCommissionDocument {

    /** Surrogate key from the {@code train_class_commissions} sequence. */
    @Id
    private Long id;

    /** Organization that owns this rate; absent = the rate shared by every organization. */
    @Field("tenant_id")
    private String tenantId;

    /** IRCTC class code; unique per organization (and among the shared rates). */
    @Indexed(name = "idx_train_class_commissions_class_code")
    @Field("class_code")
    private String classCode;

    @Field("commission_type")
    private String commissionType;

    @Field("commission_value")
    private BigDecimal commissionValue;

    /** Currency (ISO 4217) of a flat {@code commissionValue}; absent on documents written before it existed (a flat value then reads as INR). */
    @Field("commission_value_currency")
    private String commissionValueCurrency;

    @Field("description")
    private String description;

    @Field("last_change_reason")
    private String lastChangeReason;

    @Field("created_at")
    private Instant createdAt;

    @Field("updated_at")
    private Instant updatedAt;

    @Field("created_by")
    private String createdBy;

    @Field("updated_by")
    private String updatedBy;
}
