package com.railcab.searchsync.support;

import de.flapdoodle.embed.mongo.commands.ServerAddress;
import de.flapdoodle.embed.mongo.distribution.Versions;
import de.flapdoodle.embed.mongo.transitions.Mongod;
import de.flapdoodle.embed.mongo.transitions.RunningMongodProcess;
import de.flapdoodle.embed.process.distribution.Version;
import de.flapdoodle.reverse.TransitionWalker;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.io.IOException;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import javax.sql.DataSource;

/**
 * One embedded MongoDB and one embedded PostgreSQL for the whole test run (started on first use, stopped at JVM exit). No
 * Docker: both are native binaries, the same approach as Rider_AuditService's tests.
 */
public final class EmbeddedDatabases {

    private static final String MONGO_VERSION = "7.0.5";

    private static TransitionWalker.ReachedState<RunningMongodProcess> mongo;
    private static EmbeddedPostgres postgres;

    private EmbeddedDatabases() {
    }

    /** MongoDB connection string of the embedded server. */
    public static synchronized String mongoUri() {
        if (mongo == null) {
            mongo = Mongod.instance().start(Versions.withFeatures(Version.of(MONGO_VERSION)));
            Runtime.getRuntime().addShutdownHook(new Thread(() -> mongo.close()));
        }
        ServerAddress address = mongo.current().getServerAddress();
        return "mongodb://" + address.getHost() + ":" + address.getPort();
    }

    private static synchronized EmbeddedPostgres postgres() {
        if (postgres == null) {
            try {
                postgres = EmbeddedPostgres.builder().start();
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                try {
                    postgres.close();
                } catch (IOException ignored) {
                    // shutting down
                }
            }));
        }
        return postgres;
    }

    /** JDBC URL of a database of the embedded PostgreSQL (created when absent). */
    public static String postgresUrl(String database) {
        EmbeddedPostgres pg = postgres();
        try (Connection c = pg.getPostgresDatabase().getConnection(); Statement s = c.createStatement()) {
            s.execute("CREATE DATABASE " + database);
        } catch (SQLException e) {
            if (!"42P04".equals(e.getSQLState())) {
                throw new IllegalStateException(e);
            }
        }
        return pg.getJdbcUrl("postgres", database);
    }

    /** A data source on a database of the embedded PostgreSQL. */
    public static DataSource postgresDataSource(String database) {
        EmbeddedPostgres pg = postgres();
        postgresUrl(database);
        return new org.springframework.jdbc.datasource.DriverManagerDataSource(pg.getJdbcUrl("postgres", database), "postgres", "postgres");
    }
}
