package com.railcab.train.account.persistence.mongo;

import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

import java.time.Instant;

/**
 * MongoDB representation of an {@code IrctcAccount} (collection {@code irctc_accounts}). One login can be
 * linked once per user (unique {@code (user_id, irctc_user_login)}). Globally, a login can be held by only
 * one non-deleted account: {@link #activeLoginKey} carries {@code lower(login)} while the account is not
 * DELETED and is absent otherwise, under a unique sparse index.
 */
@Document(collection = "irctc_accounts")
@CompoundIndex(name = "uk_irctc_accounts_user_login", def = "{'user_id': 1, 'irctc_user_login': 1}", unique = true)
@CompoundIndex(name = "idx_irctc_accounts_user_list", def = "{'user_id': 1, 'created_at': -1}")
@Getter
@Setter
public class IrctcAccountDocument {

    /** Surrogate key from the {@code irctc_accounts} sequence. */
    @Id
    private Long id;

    /** Organization the record belongs to; absent for records stored before organizations. */
    @Indexed(name = "idx_irctc_accounts_tenant")
    @Field("tenant_id")
    private String tenantId;

    @Field("user_id")
    private String userId;

    @Field("irctc_user_login")
    private String irctcUserLogin;

    @Field("is_primary")
    private Boolean isPrimary;

    /** Upper-case status (ACTIVE, DELETED, ...). */
    @Indexed
    @Field("status")
    private String status;

    /** {@code lower(login)} while the account is not DELETED; absent otherwise. Unique and sparse. */
    @Indexed(name = "uk_irctc_accounts_active_login", unique = true, sparse = true)
    @Field("active_login_key")
    private String activeLoginKey;

    @Field("created_at")
    private Instant createdAt;

    @Field("updated_at")
    private Instant updatedAt;

    @Field("created_by")
    private String createdBy;

    @Field("updated_by")
    private String updatedBy;
}
