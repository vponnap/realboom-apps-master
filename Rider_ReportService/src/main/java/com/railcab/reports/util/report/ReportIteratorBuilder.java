package com.railcab.reports.util.report;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

import org.bson.Document;
import org.springframework.stereotype.Component;

import com.mongodb.client.MongoCursor;
import com.railcab.reports.constants.ReportsConstants;

import lombok.extern.slf4j.Slf4j;

/**
 * Builds unified iterators across Mongo cursor or generic iterators.
 */
@Component
@Slf4j
public class ReportIteratorBuilder {

    private final ReportDocumentMapper documentMapper;

    public ReportIteratorBuilder(ReportDocumentMapper documentMapper) {
        this.documentMapper = documentMapper;
    }

    /**
     * Builds a unified iterator over the data source.
     */
    public Iterator<Map<String, Object>> buildUnifiedIterator(UnifiedDataIterator dataSource) {
        if (dataSource.getSingleIterator() != null) {
            log.info(ReportsConstants.LOG_ITERATOR_GENERIC);
            return dataSource.getSingleIterator();
        }
        MongoCursor<Document> cursor = dataSource.getSingleCursor();
        if (cursor == null) {
            throw new IllegalStateException(ReportsConstants.ERR_NO_CURSOR_OR_ITERATOR);
        }
        log.info(ReportsConstants.LOG_ITERATOR_MONGO);
        return new Iterator<>() {
            @Override
            public boolean hasNext() {
                return cursor.hasNext();
            }

            @Override
            public Map<String, Object> next() {
                Document doc = cursor.next();
                Map<String, Object> map = new LinkedHashMap<>();
                documentMapper.convertDocument(doc, map);
                return map;
            }
        };
    }
}

