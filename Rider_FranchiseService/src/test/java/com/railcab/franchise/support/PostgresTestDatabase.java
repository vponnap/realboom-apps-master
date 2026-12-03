package com.railcab.franchise.support;

import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;

/**
 * One real PostgreSQL per test JVM (no Docker), with the service's own Flyway migrations applied. {@link #reset()} gives a test
 * an empty, freshly migrated schema, so the stores are tested against the same SQL and constraints as in production.
 */
public final class PostgresTestDatabase {

    /** The moment every store test runs at. */
    public static final Instant NOW = Instant.parse("2026-10-31T10:00:00Z");

    public static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private static final EmbeddedPostgres POSTGRES = start();

    private final DataSource dataSource = POSTGRES.getPostgresDatabase();
    private final NamedParameterJdbcTemplate jdbc = new NamedParameterJdbcTemplate(dataSource);
    private final TransactionTemplate transaction = new TransactionTemplate(new DataSourceTransactionManager(dataSource));

    private static EmbeddedPostgres start() {
        try {
            return EmbeddedPostgres.builder().start();
        } catch (IOException e) {
            throw new IllegalStateException("The embedded PostgreSQL could not be started", e);
        }
    }

    /** A database with the schema and nothing in it. */
    public static PostgresTestDatabase fresh() {
        PostgresTestDatabase database = new PostgresTestDatabase();
        database.reset();
        return database;
    }

    /** Drops everything and applies the migrations again. */
    public void reset() {
        Flyway flyway = Flyway.configure().dataSource(dataSource).locations("classpath:db/migration").cleanDisabled(false).load();
        flyway.clean();
        flyway.migrate();
    }

    /** The JDBC URL of the shared server, for tests that start the whole application. */
    public static String jdbcUrl() {
        return POSTGRES.getJdbcUrl("postgres", "postgres");
    }

    public DataSource dataSource() {
        return dataSource;
    }

    public NamedParameterJdbcTemplate jdbc() {
        return jdbc;
    }

    public TransactionTemplate transaction() {
        return transaction;
    }

    /** A second, empty database on the same server (for the data-copy test, which needs the UAM database next to this one). */
    public static DataSource createDatabase(String name) {
        try (var connection = POSTGRES.getPostgresDatabase().getConnection(); var statement = connection.createStatement()) {
            statement.execute("drop database if exists " + name);
            statement.execute("create database " + name);
            return POSTGRES.getDatabase("postgres", name);
        } catch (java.sql.SQLException e) {
            throw new IllegalStateException("Could not create the database " + name, e);
        }
    }
}
