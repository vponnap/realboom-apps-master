package com.railcab.searchsync.domain.job;

import com.railcab.searchsync.domain.error.InvalidJobException;
import java.time.ZoneId;
import java.util.Map;

/**
 * A named source database. Secrets come from the environment or a secret store through property placeholders; they are
 * never part of the repository. {@link #toString()} does not print them.
 *
 * @param name     the name jobs refer to
 * @param type     {@code mongodb}, {@code jdbc} or an SPI type
 * @param url      JDBC URL or MongoDB connection string
 * @param username JDBC user (MongoDB: in the URI)
 * @param password JDBC password (MongoDB: in the URI)
 * @param database MongoDB database name
 * @param zone     zone used to read zone-less timestamps (default UTC)
 * @param options  free-form options (pool size, driver class, SPI settings)
 */
public record ConnectionSpec(String name, String type, String url, String username, String password, String database,
                             ZoneId zone, Map<String, String> options) {

    public ConnectionSpec {
        if (name == null || name.isBlank() || type == null || type.isBlank()) {
            throw new InvalidJobException("a connection needs a name and a type");
        }
        zone = zone == null ? ZoneId.of("UTC") : zone;
        options = options == null ? Map.of() : Map.copyOf(options);
    }

    @Override
    public String toString() {
        return "ConnectionSpec[name=" + name + ", type=" + type + ", database=" + database + "]";
    }
}
