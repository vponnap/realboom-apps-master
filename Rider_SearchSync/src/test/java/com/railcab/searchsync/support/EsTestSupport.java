package com.railcab.searchsync.support;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import com.railcab.searchsync.adapter.out.elasticsearch.ElasticsearchIndexGateway;
import com.railcab.searchsync.adapter.out.elasticsearch.SpringDataDocumentSerializer;
import org.springframework.data.elasticsearch.client.elc.ElasticsearchTemplate;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;

/** Builds the real Elasticsearch client, Spring Data operations, gateway and serializer against a local stub. */
public final class EsTestSupport {

    private EsTestSupport() {
    }

    public static ElasticsearchClient client(String url) {
        return ElasticsearchClient.of(b -> b.host(url));
    }

    public static ElasticsearchOperations operations(ElasticsearchClient client) {
        return new ElasticsearchTemplate(client);
    }

    public static ElasticsearchIndexGateway gateway(String url) {
        ElasticsearchClient client = client(url);
        return new ElasticsearchIndexGateway(client, operations(client));
    }

    public static SpringDataDocumentSerializer serializer() {
        return new SpringDataDocumentSerializer(operations(client("http://127.0.0.1:1")).getElasticsearchConverter());
    }
}
