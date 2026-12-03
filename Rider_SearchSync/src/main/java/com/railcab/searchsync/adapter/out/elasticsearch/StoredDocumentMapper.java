package com.railcab.searchsync.adapter.out.elasticsearch;

import com.railcab.searchsync.domain.document.SearchDocument;
import com.railcab.searchsync.domain.document.SearchSlots;
import java.util.Map;
import org.springframework.beans.DirectFieldAccessor;

/** Copies a {@link SearchDocument} into the annotated storage class, field by field (no getters or setters exist). */
final class StoredDocumentMapper {

    private StoredDocumentMapper() {
    }

    /** The storage form of a document. */
    static ElasticsearchStoredDocument toStored(SearchDocument document) {
        ElasticsearchStoredDocument stored = new ElasticsearchStoredDocument();
        DirectFieldAccessor fields = new DirectFieldAccessor(stored);
        fields.setPropertyValue(ElasticsearchFields.ID, document.id());
        fields.setPropertyValue(ElasticsearchFields.MODEL, document.model());
        fields.setPropertyValue(ElasticsearchFields.MODEL_KEY, document.modelKey());
        fields.setPropertyValue(ElasticsearchFields.OWNER_KEY, document.ownerKey());
        fields.setPropertyValue("tenantId", document.tenantId());
        for (Map.Entry<String, Object> slot : document.slots().entrySet()) {
            fields.setPropertyValue(slot.getKey(), slot.getValue());
        }
        fields.setPropertyValue(SearchSlots.CREATED_AT, document.createdAt());
        fields.setPropertyValue(ElasticsearchFields.UPDATED_AT, document.updatedAt());
        return stored;
    }
}
