package com.railcab.searchsync.adapter.out.elasticsearch;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.railcab.searchsync.domain.document.DocumentSerializer;
import com.railcab.searchsync.domain.document.SearchDocument;
import java.util.Collection;
import org.springframework.data.elasticsearch.core.convert.ElasticsearchConverter;

/**
 * Serialises documents with the same Spring Data Elasticsearch converter, from the same annotated class, that
 * Rider_SearchAPI uses, so that the JSON stored by a sync is the JSON the event path would store.
 */
public final class SpringDataDocumentSerializer implements DocumentSerializer {

    private final ElasticsearchConverter converter;
    private final ObjectMapper json = new ObjectMapper();

    public SpringDataDocumentSerializer(ElasticsearchConverter converter) {
        this.converter = converter;
    }

    @Override
    public String toIndexJson(SearchDocument document) {
        return converter.mapObject(StoredDocumentMapper.toStored(document)).toJson();
    }

    @Override
    public String toMergeJson(SearchDocument document, Collection<String> mappedSlots) {
        String full = toIndexJson(document);
        try {
            ObjectNode node = (ObjectNode) json.readTree(full);
            for (String slot : mappedSlots) {
                if (!node.has(slot)) {
                    node.putNull(slot);
                }
            }
            return json.writeValueAsString(node);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("the converter produced invalid JSON", e);
        }
    }
}
