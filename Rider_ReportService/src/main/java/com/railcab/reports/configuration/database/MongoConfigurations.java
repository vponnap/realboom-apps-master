package com.railcab.reports.configuration.database;

import com.mongodb.ConnectionString;
import com.mongodb.MongoClientSettings;
import com.mongodb.ReadPreference;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.railcab.reports.constants.ReportsConstants;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationContextException;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.data.mongodb.MongoDatabaseFactory;
import org.springframework.data.mongodb.core.MongoTemplate;
import com.railcab.reports.tenant.mongo.TenantScopedMongoTemplate;
import org.springframework.data.mongodb.core.SimpleMongoClientDatabaseFactory;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;
import java.io.InputStream;
import java.security.KeyStore;
import java.util.concurrent.TimeUnit;

/**
 * Spring configuration class for initializing MongoDB components such as
 * {@link MongoClient}, {@link MongoDatabaseFactory}, and {@link MongoTemplate}.
 * <p>
 * This configuration supports both SSL-enabled and non-SSL MongoDB connections.
 * When SSL is enabled, the configuration loads a PKCS12 keystore, initializes a
 * custom SSLContext, and applies it to the MongoClient connection settings.
 * </p>
 *
 * <p>
 * <b>Features:</b>
 * </p>
 * <ul>
 * <li>Supports secure MongoDB connections using custom SSL certificates.</li>
 * <li>Supports non-SSL connections with minimal configuration.</li>
 * <li>Loads keystore from classpath when SSL is enabled.</li>
 * <li>Exposes Spring beans for MongoClient, MongoTemplate, and
 * MongoDatabaseFactory.</li>
 * <li>Provides logging for debugging SSL and non-SSL initialization flows.</li>
 * </ul>
 */
@Configuration
@ConditionalOnProperty(prefix = "reports.mongo", name = "enabled", havingValue = "true", matchIfMissing = true)
public class MongoConfigurations {

    private static final Logger LOGGER = LoggerFactory.getLogger(MongoConfigurations.class);
    private MongoClient primaryMongoClient;
    private MongoClient secondaryMongoClient;

    @Value("${spring.data.mongodb.uri}")
    private String mongoUri;

    @Value("${spring.data.mongodb.ssl.enabled:false}")
    private boolean sslEnabled;

    @Value("${spring.data.mongodb.ssl.key-store-file:}")
    private String keyStorePathFile;

    @Value("${spring.data.mongodb.ssl.key-store-password:}")
    private String keyStorePassword;

    @Value("${spring.data.mongodb.database}")
    private String databaseName;

    /**
     * Creates and configures a {@link MongoClient} bean based on SSL configuration.
     * <p>
     * If SSL is enabled:
     * </p>
     * <ul>
     * <li>Loads a PKCS12 keystore from the classpath.</li>
     * <li>Initializes a {@link TrustManagerFactory} using the keystore.</li>
     * <li>Builds a custom {@link SSLContext} with the loaded certificate.</li>
     * <li>Applies SSL settings to MongoClientSettings.</li>
     * </ul>
     * <p>
     * If SSL is disabled:
     * </p>
     * <ul>
     * <li>Creates a standard non-SSL MongoClient using only the connection
     * string.</li>
     * </ul>
     *
     * @return a fully configured {@link MongoClient} instance with or without SSL.
     * @throws ApplicationContextException if SSL initialization or MongoClient
     *                                     creation fails.
     */
    /**
     * Opens the Mongo TLS keystore. The original build shipped the keystore inside the jar; it is now supplied at runtime:
     * a plain value is a file path on disk, and {@code classpath:} / {@code file:} prefixes are honoured.
     */
    private static InputStream openKeyStore(String location) throws java.io.IOException {
        if (location == null || location.isBlank()) {
            return null;
        }
        org.springframework.core.io.Resource resource = location.startsWith("classpath:") || location.startsWith("file:")
                ? new org.springframework.core.io.DefaultResourceLoader().getResource(location)
                : new org.springframework.core.io.FileSystemResource(location);
        return resource.exists() ? resource.getInputStream() : null;
    }

    private MongoClientSettings buildSettings(ReadPreference readPreference) throws Exception {
        MongoClientSettings.Builder builder = MongoClientSettings.builder().applyConnectionString(new ConnectionString(mongoUri)).readPreference(readPreference)
                // Connection Pool Settings
                .applyToConnectionPoolSettings(pool -> pool.maxSize(100)  // Maximum connections in pool
                        .minSize(10)                      // Minimum idle connections
                        .maxWaitTime(5, TimeUnit.SECONDS) // Wait time for connection from pool
                        .maxConnectionIdleTime(60, TimeUnit.SECONDS) // Close idle connections
                        .maxConnectionLifeTime(600, TimeUnit.SECONDS) // Recycle old connections
                )
                // Socket Settings
                .applyToSocketSettings(socket -> socket.connectTimeout(5, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS))
                // Cluster Settings (fail fast if node unavailable)
                .applyToClusterSettings(cluster -> cluster.serverSelectionTimeout(5, TimeUnit.SECONDS));
        // SSL Configuration
        if (sslEnabled) {
            KeyStore keyStore = KeyStore.getInstance(ReportsConstants.KEYSTORE_TYPE_PKCS12);
            try (InputStream ksStream = openKeyStore(keyStorePathFile)) {
                if (ksStream == null) {
                    throw new IllegalArgumentException(ReportsConstants.ERR_KEYSTORE_NOT_FOUND_PREFIX + keyStorePathFile);
                }
                keyStore.load(ksStream, keyStorePassword.toCharArray());
            }
            TrustManagerFactory tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            tmf.init(keyStore);
            KeyManagerFactory kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
            kmf.init(keyStore, keyStorePassword.toCharArray());
            SSLContext sslContext = SSLContext.getInstance("TLS");
            sslContext.init(kmf.getKeyManagers(), tmf.getTrustManagers(), null);
            builder.applyToSslSettings(ssl -> {
                ssl.enabled(true);
                ssl.context(sslContext);
                ssl.invalidHostNameAllowed(true);
            });
            LOGGER.info("MongoClient configured with SSL + Connection Pooling");
        } else {
            LOGGER.info("MongoClient configured WITHOUT SSL + Connection Pooling");
        }
        return builder.build();
    }

    /**
     * Creates a {@link MongoDatabaseFactory} using the configured MongoClient and
     * database name.
     * <p>
     * This factory is used internally by Spring Data MongoDB to manage database
     * connections and is required for initializing {@link MongoTemplate}.
     * </p>
     *
     * @return a {@link MongoDatabaseFactory} bound to the configured MongoDB
     * database.
     */
    @Primary
    @Bean("mongoTemplate")
    public MongoTemplate mongoTemplate(@Qualifier("primaryMongoDbFactory") MongoDatabaseFactory dbFactory) {
        return new TenantScopedMongoTemplate(dbFactory);
    }

    @Bean("secondaryMongoTemplate")
    @ConditionalOnProperty(prefix = "reports.mongo", name = "secondary-enabled", havingValue = "true")
    public MongoTemplate secondaryMongoTemplate(@Qualifier("secondaryMongoDbFactory") MongoDatabaseFactory dbFactory) {
        if (dbFactory == null) {
            LOGGER.warn("Secondary MongoTemplate NOT created because secondary DB factory was null.");
            return null;
        }
        return new TenantScopedMongoTemplate(dbFactory);
    }

    /**
     * Creates a {@link MongoTemplate} bean which provides high-level operations for
     * interacting with MongoDB.
     * <p>
     * {@link MongoTemplate} is the core class in Spring Data MongoDB responsible
     * for:
     * </p>
     * <ul>
     * <li>Query execution</li>
     * <li>CRUD operations</li>
     * <li>Aggregation pipelines</li>
     * <li>Index management</li>
     * </ul>
     *
     * @return a fully configured {@link MongoTemplate} instance.
     */
    @Primary
    @Bean("primaryMongoDbFactory")
    public MongoDatabaseFactory primaryMongoDbFactory() {
        try {
            primaryMongoClient = MongoClients.create(buildSettings(ReadPreference.primary()));
            return new SimpleMongoClientDatabaseFactory(primaryMongoClient, databaseName);
        } catch (Exception e) {
            LOGGER.error("Failed to create primary MongoDB factory: {}", e.getMessage(), e);
            throw new RuntimeException("Primary MongoDB factory setup failed", e);
        }
    }

    @Bean("secondaryMongoDbFactory")
    @ConditionalOnProperty(prefix = "reports.mongo", name = "secondary-enabled", havingValue = "true")
    public MongoDatabaseFactory secondaryMongoDbFactory() {
        ConnectionString conn = new ConnectionString(mongoUri);
        if (conn.getRequiredReplicaSetName() == null) {
            LOGGER.warn("Replica set NOT configured → Secondary MongoClient will NOT be created.");
            return null;
        }
        try {
            secondaryMongoClient = MongoClients.create(buildSettings(ReadPreference.secondaryPreferred()));
            return new SimpleMongoClientDatabaseFactory(secondaryMongoClient, databaseName);
        } catch (Exception e) {
            LOGGER.error("Failed to create secondary MongoDB factory: {}", e.getMessage(), e);
            throw new RuntimeException("Secondary MongoDB factory setup failed", e);
        }
    }

    @Bean
    @Primary
    public MongoClient mongoClient() {
        try {
            return MongoClients.create(buildSettings(ReadPreference.primary()));
        } catch (Exception e) {
            throw new RuntimeException("Failed to create MongoClient", e);
        }
    }

    @PreDestroy
    public void closeClients() {
        if (primaryMongoClient != null) {
            primaryMongoClient.close();
            LOGGER.info("Primary MongoClient closed.");
        }
        if (secondaryMongoClient != null) {
            secondaryMongoClient.close();
            LOGGER.info("Secondary MongoClient closed.");
        }
    }
}
