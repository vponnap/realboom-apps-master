package com.rider.workflowservice.testsupport;

import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * A loopback-only HTTP server for tests of outbound clients: answers each path prefix with a canned status and JSON body
 * and records what it was asked. Never reaches the network; the port is chosen by the operating system.
 */
public final class StubHttpServer implements AutoCloseable {

    /** One request the stub received. */
    public record Received(String method, String path, String query, Map<String, String> headers, byte[] body) {
        public String bodyText() {
            return new String(body, StandardCharsets.UTF_8);
        }
    }

    private record Canned(int status, String contentType, byte[] body) {
    }

    private final HttpServer server;
    private final Map<String, Canned> routes = new ConcurrentHashMap<>();
    private final List<Received> requests = new CopyOnWriteArrayList<>();

    public StubHttpServer() {
        try {
            server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot start the stub HTTP server", e);
        }
        server.createContext("/", exchange -> {
            try (InputStream in = exchange.getRequestBody()) {
                byte[] body = in.readAllBytes();
                Map<String, String> headers = new ConcurrentHashMap<>();
                exchange.getRequestHeaders().forEach((k, v) -> headers.put(k.toLowerCase(), String.join(",", v)));
                String path = exchange.getRequestURI().getPath();
                requests.add(new Received(exchange.getRequestMethod(), path, exchange.getRequestURI().getRawQuery(), headers, body));
                Canned canned = routes.entrySet().stream()
                        .filter(e -> path.startsWith(e.getKey()))
                        .max(java.util.Comparator.comparingInt(e -> e.getKey().length()))
                        .map(Map.Entry::getValue).orElse(new Canned(404, "application/json", "{}".getBytes(StandardCharsets.UTF_8)));
                exchange.getResponseHeaders().set("Content-Type", canned.contentType());
                exchange.sendResponseHeaders(canned.status(), canned.body().length == 0 ? -1 : canned.body().length);
                if (canned.body().length > 0) {
                    exchange.getResponseBody().write(canned.body());
                }
            } finally {
                exchange.close();
            }
        });
        server.start();
    }

    /** Answers every request whose path starts with {@code pathPrefix} (the longest matching prefix wins). */
    public StubHttpServer respond(String pathPrefix, int status, String json) {
        routes.put(pathPrefix, new Canned(status, "application/json", json.getBytes(StandardCharsets.UTF_8)));
        return this;
    }

    /** Answers with raw bytes and a content type. */
    public StubHttpServer respondBytes(String pathPrefix, int status, String contentType, byte[] body) {
        routes.put(pathPrefix, new Canned(status, contentType, body));
        return this;
    }

    public String url() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    public List<Received> requests() {
        return requests;
    }

    public long countOf(String pathPrefix) {
        return requests.stream().filter(r -> r.path().startsWith(pathPrefix)).count();
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
