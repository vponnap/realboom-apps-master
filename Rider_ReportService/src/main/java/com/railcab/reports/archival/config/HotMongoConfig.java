package com.railcab.reports.archival.config;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.mongo.MongoProperties;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.data.mongodb.MongoDatabaseFactory;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.SimpleMongoClientDatabaseFactory;

// Archival is an optional feature (see ArchivalProperties.enabled / archival.enabled, off by
// default) -- without this gate, a hot-tier MongoClient is always built even when nothing uses
// it, and fails hard at startup if spring.data.mongodb.* is ever unresolvable in an environment
// that never intended to run archival at all.
@Configuration
@Primary
@ConditionalOnProperty(prefix = "archival", name = "enabled", havingValue = "true")
public class HotMongoConfig {

    @Bean
    @Primary
    @ConfigurationProperties(prefix = "spring.data.mongodb")
    public MongoProperties hotMongoProperties() {
        return new MongoProperties();
    }

    @Bean
    public MongoDatabaseFactory hotMongoDbFactory(
            @Qualifier("hotMongoProperties") MongoProperties properties) {
        return new SimpleMongoClientDatabaseFactory(properties.getUri());
    }

    @Bean(name = "hotMongoTemplate")
    public MongoTemplate hotMongoTemplate(
            @Qualifier("hotMongoDbFactory") MongoDatabaseFactory factory) {
        return new com.railcab.reports.tenant.mongo.TenantScopedMongoTemplate(factory);
    }
}
