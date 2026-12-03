package com.railcab.reports.persistence;

import java.io.IOException;

import de.flapdoodle.embed.mongo.commands.ServerAddress;
import de.flapdoodle.embed.mongo.distribution.Version;
import de.flapdoodle.embed.mongo.transitions.Mongod;
import de.flapdoodle.embed.mongo.transitions.RunningMongodProcess;
import de.flapdoodle.reverse.StateID;
import de.flapdoodle.reverse.TransitionWalker;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;

/**
 * JVM-wide embedded databases for the persistence tests: a real MongoDB 7 and a real PostgreSQL (binaries are downloaded
 * once and cached; no Docker). Both start lazily on first use and stop with the JVM.
 */
public final class EmbeddedDatabases {

    private static TransitionWalker.ReachedState<RunningMongodProcess> mongo;
    private static EmbeddedPostgres postgres;

    private EmbeddedDatabases() {
    }

    /** Connection string of the embedded MongoDB. */
    public static synchronized String mongoUri() {
        if (mongo == null) {
            mongo = Mongod.instance().transitions(Version.Main.V7_0).walker()
                    .initState(StateID.of(RunningMongodProcess.class));
            Runtime.getRuntime().addShutdownHook(new Thread(() -> mongo.close()));
        }
        ServerAddress address = mongo.current().getServerAddress();
        return "mongodb://" + address.getHost() + ":" + address.getPort();
    }

    /** The embedded PostgreSQL server (database {@code postgres}, user {@code postgres}, empty password). */
    public static synchronized EmbeddedPostgres postgres() throws IOException {
        if (postgres == null) {
            postgres = EmbeddedPostgres.builder().start();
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

    /** JDBC url of a fresh, empty database with the given name on the embedded server. */
    public static String freshPostgresDatabase(String name) throws Exception {
        EmbeddedPostgres server = postgres();
        try (var connection = server.getPostgresDatabase().getConnection(); var statement = connection.createStatement()) {
            statement.execute("DROP DATABASE IF EXISTS " + name);
            statement.execute("CREATE DATABASE " + name);
        }
        return server.getJdbcUrl("postgres", name);
    }
}
