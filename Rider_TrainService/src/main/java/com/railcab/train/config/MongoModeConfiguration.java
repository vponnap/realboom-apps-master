package com.railcab.train.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.mongodb.config.EnableMongoAuditing;
import org.springframework.transaction.support.TransactionOperations;

/**
 * Wiring that only applies when the service runs on MongoDB.
 *
 * <p>Services run their short database steps through a {@link TransactionOperations}. With PostgreSQL
 * that is Spring's {@code TransactionTemplate}; with MongoDB there is no transaction manager (a
 * standalone server does not support multi-document transactions), so the steps run without one.
 * Correctness does not depend on multi-document atomicity: every guarded change is a single-document
 * update protected by optimistic locking or a unique index, exactly as on PostgreSQL.
 */
@Configuration
@ConditionalOnProperty(prefix = "railcab.train.persistence", name = "type", havingValue = "mongo", matchIfMissing = true)
@EnableMongoAuditing
public class MongoModeConfiguration {

    @Bean
    public TransactionOperations transactionOperations() {
        return TransactionOperations.withoutTransaction();
    }
}
