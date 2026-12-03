package com.railcab.reports.datasources.mongo.cursor;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

import org.bson.Document;

import com.mongodb.client.MongoCursor;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;

public class MultiCollectionMongoIterator implements Iterator<Map<String, Object>> {

    private final Map<String, MongoCursor<Document>> cursors;

    public MultiCollectionMongoIterator(
            Map<String, MongoCursor<Document>> cursors,
            ReportSpec spec
    ) {
        this.cursors = cursors;
    }

    @Override
    public boolean hasNext() {
        return cursors.values().stream().anyMatch(MongoCursor::hasNext);
    }

    @Override
    public Map<String, Object> next() {
        Map<String, Object> merged = new LinkedHashMap<>();
        for (Map.Entry<String, MongoCursor<Document>> entry : cursors.entrySet()) {
            if (!entry.getValue().hasNext()) continue;
            Document doc = entry.getValue().next();
            Map<String, Object> map = new LinkedHashMap<>();
            doc.forEach(map::put);
            // Prefix or map using multiCollectionHeaderColumns
            merged.putAll(map);
        }
        return merged;
    }
}
