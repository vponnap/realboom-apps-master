package com.rider.admin.shared.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.mongodb.config.EnableMongoAuditing;

/**
 * Mongo-only wiring, active when rider.admin.persistence.type=mongo (the default). Fills
 * @CreatedDate / @LastModifiedDate on save; the Postgres store does the same itself.
 */
@Configuration
@ConditionalOnProperty(prefix = "rider.admin.persistence", name = "type", havingValue = "mongo", matchIfMissing = true)
@EnableMongoAuditing
public class MongoPersistenceConfig {
}
