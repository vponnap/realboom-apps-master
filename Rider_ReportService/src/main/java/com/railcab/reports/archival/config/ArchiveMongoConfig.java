package com.railcab.reports.archival.config;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.mongo.MongoProperties;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.mongodb.MongoDatabaseFactory;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.SimpleMongoClientDatabaseFactory;

// Archival is an optional feature (see ArchivalProperties.enabled / archival.enabled, off by
// default) -- without this gate, an archive-tier MongoClient is always built even when nothing
// uses it, and fails hard at startup if archive.mongodb.* is ever unresolvable in an environment
// that never intended to run archival at all.
@Configuration
@ConditionalOnProperty(prefix = "archival", name = "enabled", havingValue = "true")
public class ArchiveMongoConfig {

    @Bean
    @ConfigurationProperties(prefix = "archive.mongodb")
    public MongoProperties archiveMongoProperties() {
        return new MongoProperties();
    }

    @Bean
    public MongoDatabaseFactory archiveMongoDbFactory(
            @Qualifier("archiveMongoProperties") MongoProperties properties) {
        return new SimpleMongoClientDatabaseFactory(properties.getUri());
    }

    @Bean(name = "archiveMongoTemplate")
    public MongoTemplate archiveMongoTemplate(
            @Qualifier("archiveMongoDbFactory") MongoDatabaseFactory factory) {
        return new com.railcab.reports.tenant.mongo.TenantScopedMongoTemplate(factory);
    }
}
