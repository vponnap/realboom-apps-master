package com.railcab.searchsync.support;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * A local HTTP stub of the few Elasticsearch endpoints this service uses (index exists/get/create, bulk, refresh, count,
 * search with search_after, mget). No Docker and no real engine: it stores documents in memory and can be scripted to answer
 * a bulk request with a failure status. It speaks enough of the protocol for the real Elasticsearch Java client.
 */
public final class FakeElasticsearchServer implements AutoCloseable {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final HttpServer server;
    public final Map<String, Map<String, Map<String, Object>>> indices = new TreeMap<>();
    public final Map<String, JsonNode> createdBodies = new LinkedHashMap<>();
    public final Map<String, JsonNode> mappingBodies = new LinkedHashMap<>();
    public final List<String> bulkBodies = new CopyOnWriteArrayList<>();
    /** Bulk request failures (HTTP status) to answer on the next bulk requests, in order. */
    public final Deque<Integer> bulkStatuses = new ArrayDeque<>();
    /** Document ids to refuse with the given item status on their first appearance in a bulk request. */
    public final Map<String, Integer> itemStatuses = new LinkedHashMap<>();
    public volatile int bulkRequests;

    public FakeElasticsearchServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", this::handle);
        server.start();
    }

    public String url() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    public Map<String, Map<String, Object>> index(String name) {
        return indices.computeIfAbsent(name, n -> new TreeMap<>());
    }

    @Override
    public void close() {
        server.stop(0);
    }

    private void handle(HttpExchange ex) throws IOException {
        try {
            String method = ex.getRequestMethod();
            String path = ex.getRequestURI().getPath();
            String body = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            String[] parts = path.replaceFirst("^/", "").split("/");
            if (path.endsWith("/_bulk") || path.equals("/_bulk")) {
                bulk(ex, parts.length > 1 ? parts[0] : null, body);
            } else if (parts.length == 2 && parts[1].equals("_mapping") && method.equals("PUT")) {
                if (!indices.containsKey(parts[0])) {
                    reply(ex, 404, error(404, "index_not_found_exception", parts[0]));
                } else {
                    mappingBodies.put(parts[0], readTree(body));
                    reply(ex, 200, "{\"acknowledged\":true}");
                }
            } else if (parts.length == 2 && parts[1].equals("_refresh")) {
                reply(ex, 200, "{\"_shards\":{\"total\":1,\"successful\":1,\"failed\":0}}");
            } else if (parts.length == 2 && parts[1].equals("_count")) {
                count(ex, parts[0], body);
            } else if (parts.length == 2 && parts[1].equals("_search")) {
                search(ex, parts[0], body);
            } else if (parts.length == 2 && parts[1].equals("_mget")) {
                mget(ex, parts[0], body);
            } else if (parts.length == 1 && !parts[0].startsWith("_")) {
                indexResource(ex, method, parts[0], body);
            } else {
                reply(ex, 404, error(404, "no_handler", path));
            }
        } catch (RuntimeException e) {
            reply(ex, 500, error(500, "stub_failure", String.valueOf(e)));
        }
    }

    private void indexResource(HttpExchange ex, String method, String name, String body) throws IOException {
        switch (method) {
            case "HEAD" -> reply(ex, indices.containsKey(name) ? 200 : 404, "");
            case "GET" -> {
                if (!indices.containsKey(name)) {
                    reply(ex, 404, error(404, "index_not_found_exception", name));
                } else {
                    reply(ex, 200, "{\"" + name + "\":{\"aliases\":{},\"mappings\":{},\"settings\":{}}}");
                }
            }
            case "PUT" -> {
                if (indices.containsKey(name)) {
                    reply(ex, 400, error(400, "resource_already_exists_exception", name));
                } else {
                    indices.put(name, new TreeMap<>());
                    createdBodies.put(name, body.isBlank() ? JSON.createObjectNode() : readTree(body));
                    reply(ex, 200, "{\"acknowledged\":true,\"shards_acknowledged\":true,\"index\":\"" + name + "\"}");
                }
            }
            default -> reply(ex, 405, error(405, "method_not_allowed", method));
        }
    }

    private void bulk(HttpExchange ex, String defaultIndex, String body) throws IOException {
        bulkRequests++;
        bulkBodies.add(body);
        Integer status = bulkStatuses.poll();
        if (status != null && status != 200) {
            reply(ex, status, error(status, status == 429 ? "es_rejected_execution_exception" : "scripted_failure", "scripted " + status));
            return;
        }
        String[] lines = body.split("\n");
        ArrayNode items = JSON.createArrayNode();
        boolean errors = false;
        for (int i = 0; i < lines.length; i++) {
            JsonNode action = readTree(lines[i]);
            String op = action.fieldNames().next();
            JsonNode meta = action.get(op);
            String indexName = meta.has("_index") ? meta.get("_index").asText() : defaultIndex;
            String id = meta.get("_id").asText();
            Map<String, Map<String, Object>> target = index(indexName);
            int itemStatus = 200;
            String errorType = null;
            Integer scripted = itemStatuses.remove(id);
            if (scripted != null) {
                itemStatus = scripted;
                errorType = scripted == 400 ? "mapper_parsing_exception" : "es_rejected_execution_exception";
                if (!op.equals("delete")) {
                    i++;
                }
            } else if (op.equals("index")) {
                target.put(id, map(readTree(lines[++i])));
            } else if (op.equals("update")) {
                JsonNode update = readTree(lines[++i]);
                Map<String, Object> merged = new LinkedHashMap<>(target.getOrDefault(id, new LinkedHashMap<>()));
                Map<String, Object> doc = map(update.get("doc"));
                doc.forEach((k, v) -> {
                    if (v == null) {
                        merged.remove(k);
                    } else {
                        merged.put(k, v);
                    }
                });
                target.put(id, merged);
            } else if (op.equals("delete")) {
                itemStatus = target.remove(id) == null ? 404 : 200;
            }
            ObjectNode item = JSON.createObjectNode();
            ObjectNode detail = item.putObject(op);
            detail.put("_index", indexName).put("_id", id).put("status", itemStatus);
            detail.put("result", itemStatus == 404 ? "not_found" : "updated");
            if (errorType != null) {
                errors = true;
                detail.putObject("error").put("type", errorType).put("reason", "scripted item failure");
            }
            items.add(item);
        }
        ObjectNode response = JSON.createObjectNode();
        response.put("took", 1).put("errors", errors);
        response.set("items", items);
        reply(ex, 200, response.toString());
    }

    private void count(HttpExchange ex, String index, String body) throws IOException {
        long count = filtered(index, body).size();
        reply(ex, 200, "{\"count\":" + count + ",\"_shards\":{\"total\":1,\"successful\":1,\"failed\":0}}");
    }

    private void search(HttpExchange ex, String index, String body) throws IOException {
        JsonNode request = readTree(body);
        int size = request.has("size") ? request.get("size").asInt() : 10;
        String after = request.has("search_after") ? request.get("search_after").get(0).asText() : null;
        Set<String> includes = new java.util.HashSet<>();
        JsonNode source = request.get("_source");
        if (source != null) {
            JsonNode inc = source.has("includes") ? source.get("includes") : source;
            if (inc.isArray()) {
                inc.forEach(n -> includes.add(n.asText()));
            }
        }
        List<Map.Entry<String, Map<String, Object>>> hits = new ArrayList<>(filtered(index, body).entrySet());
        hits.sort(Comparator.comparing(e -> String.valueOf(e.getValue().get("modelKey"))));
        ArrayNode out = JSON.createArrayNode();
        for (Map.Entry<String, Map<String, Object>> hit : hits) {
            String modelKey = String.valueOf(hit.getValue().get("modelKey"));
            if (after != null && modelKey.compareTo(after) <= 0) {
                continue;
            }
            if (out.size() >= size) {
                break;
            }
            ObjectNode h = out.addObject();
            h.put("_index", index).put("_id", hit.getKey());
            ObjectNode src = h.putObject("_source");
            hit.getValue().forEach((k, v) -> {
                if (includes.isEmpty() || includes.contains(k)) {
                    src.set(k, JSON.valueToTree(v));
                }
            });
            h.putArray("sort").add(modelKey);
        }
        ObjectNode response = JSON.createObjectNode();
        response.put("took", 1).put("timed_out", false);
        response.putObject("_shards").put("total", 1).put("successful", 1).put("skipped", 0).put("failed", 0);
        ObjectNode hitsNode = response.putObject("hits");
        hitsNode.putObject("total").put("value", out.size()).put("relation", "eq");
        hitsNode.set("hits", out);
        reply(ex, 200, response.toString());
    }

    private void mget(HttpExchange ex, String index, String body) throws IOException {
        JsonNode request = readTree(body);
        ArrayNode docs = JSON.createArrayNode();
        for (JsonNode id : request.get("ids")) {
            Map<String, Object> doc = index(index).get(id.asText());
            ObjectNode node = docs.addObject();
            node.put("_index", index).put("_id", id.asText()).put("found", doc != null);
            if (doc != null) {
                node.put("_version", 1).put("_seq_no", 0).put("_primary_term", 1);
                node.set("_source", JSON.valueToTree(doc));
            }
        }
        ObjectNode response = JSON.createObjectNode();
        response.set("docs", docs);
        reply(ex, 200, response.toString());
    }

    /** The documents of an index that match the term filters (model, ownerKey) of a count/search body. */
    private Map<String, Map<String, Object>> filtered(String index, String body) {
        Map<String, Map<String, Object>> all = index(index);
        Map<String, String> terms = new LinkedHashMap<>();
        if (!body.isBlank()) {
            JsonNode query = readTree(body).path("query").path("bool").path("filter");
            for (JsonNode filter : query) {
                JsonNode term = filter.path("term");
                term.fieldNames().forEachRemaining(field -> {
                    JsonNode v = term.get(field);
                    terms.put(field, v.isObject() ? v.get("value").asText() : v.asText());
                });
            }
        }
        Map<String, Map<String, Object>> result = new LinkedHashMap<>();
        all.forEach((id, doc) -> {
            boolean ok = terms.entrySet().stream().allMatch(t -> t.getValue().equals(String.valueOf(doc.get(t.getKey()))));
            if (ok) {
                result.put(id, doc);
            }
        });
        return result;
    }

    private static JsonNode readTree(String text) {
        try {
            return JSON.readTree(text);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Map<String, Object> map(JsonNode node) {
        return JSON.convertValue(node, new TypeReference<LinkedHashMap<String, Object>>() {
        });
    }

    private static String error(int status, String type, String reason) {
        return "{\"error\":{\"root_cause\":[{\"type\":\"" + type + "\",\"reason\":\"" + reason + "\"}],\"type\":\"" + type
                + "\",\"reason\":\"" + reason + "\"},\"status\":" + status + "}";
    }

    private static void reply(HttpExchange ex, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("Content-Type", "application/json");
        ex.getResponseHeaders().add("X-Elastic-Product", "Elasticsearch");
        if (ex.getRequestMethod().equals("HEAD")) {
            ex.sendResponseHeaders(status, -1);
        } else {
            ex.sendResponseHeaders(status, bytes.length);
            ex.getResponseBody().write(bytes);
        }
        ex.close();
    }
}
