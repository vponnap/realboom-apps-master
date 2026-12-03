package com.railcab.searchsync.adapter.out.mongo;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoDatabase;
import com.railcab.searchsync.domain.error.InvalidJobException;
import com.railcab.searchsync.domain.job.ConnectionSpec;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** The named MongoDB connections, opened on first use and closed with the application. */
public final class MongoConnections implements AutoCloseable {

    private final Map<String, ConnectionSpec> specs;
    private final Map<String, MongoClient> clients = new ConcurrentHashMap<>();

    public MongoConnections(Map<String, ConnectionSpec> specs) {
        this.specs = Map.copyOf(specs);
    }

    /** The database of a named connection. */
    public MongoDatabase database(String connection) {
        ConnectionSpec spec = specs.get(connection);
        if (spec == null) {
            throw new InvalidJobException("unknown MongoDB connection '" + connection + "'");
        }
        if (spec.url() == null || spec.url().isBlank()) {
            throw new InvalidJobException("MongoDB connection '" + connection + "' has no uri; set its environment variable");
        }
        if (spec.database() == null || spec.database().isBlank()) {
            throw new InvalidJobException("MongoDB connection '" + connection + "' needs a database");
        }
        MongoClient client = clients.computeIfAbsent(connection, name -> MongoClients.create(spec.url()));
        return client.getDatabase(spec.database());
    }

    @Override
    public void close() {
        clients.values().forEach(MongoClient::close);
        clients.clear();
    }
}
