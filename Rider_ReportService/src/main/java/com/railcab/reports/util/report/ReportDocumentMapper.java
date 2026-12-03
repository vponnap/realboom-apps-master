package com.railcab.reports.util.report;

import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.bson.Document;
import org.springframework.stereotype.Component;

import com.railcab.reports.constants.ReportsConstants;

import lombok.extern.slf4j.Slf4j;

/**
 * Converts Mongo documents to maps with normalized values.
 */
@Component
@Slf4j
public class ReportDocumentMapper {

    /**
     * Converts a BSON document into a map.
     */
    public void convertDocument(Document doc, Map<String, Object> map) {
        if (log.isDebugEnabled()) {
            log.debug(ReportsConstants.LOG_DOC_CONVERT_KEYS, doc.keySet());
        }
        try {
            doc.forEach((key, value) -> {
                if (log.isTraceEnabled()) {
                    log.trace(ReportsConstants.LOG_DOC_PROCESS_KEY, key,
                            value != null ? value.getClass().getSimpleName() : ReportsConstants.NULL_STRING);
                }
                if (value instanceof Document nestedDoc) {
                    Map<String, Object> nestedMap = new LinkedHashMap<>();
                    convertDocument(nestedDoc, nestedMap);
                    map.put(key, nestedMap);
                    return;
                }
                if (value instanceof List<?> list) {
                    List<Object> newList = new ArrayList<>();
                    for (Object item : list) {
                        if (item instanceof Document d) {
                            Map<String, Object> nested = new LinkedHashMap<>();
                            convertDocument(d, nested);
                            newList.add(nested);
                        } else {
                            newList.add(normalizeValue(item));
                        }
                    }
                    map.put(key, newList);
                    return;
                }
                map.put(key, normalizeValue(value));
            });
        } catch (Exception e) {
            log.error(ReportsConstants.LOG_DOC_CONVERT_ERROR, doc.keySet(), e.getMessage(), e);
            throw e;
        }
    }

    /**
     * Normalizes value types for serialization.
     */
    public Object normalizeValue(Object value) {
        try {
            if (value == null) {
                log.trace(ReportsConstants.LOG_NORMALIZE_NULL);
                return null;
            }
            if (value instanceof Date date) {
                String formatted = date.toInstant().toString().substring(0, 10);
                log.trace(ReportsConstants.LOG_NORMALIZE_DATE, formatted);
                return formatted;
            }
            if (value instanceof Long l) {
                log.trace(ReportsConstants.LOG_NORMALIZE_LONG, l);
                return l;
            }
            if (value instanceof org.bson.types.ObjectId oid) {
                String hex = oid.toHexString();
                log.trace(ReportsConstants.LOG_NORMALIZE_OBJECT_ID, hex);
                return hex;
            }
            String val = value.toString();
            log.trace(ReportsConstants.LOG_NORMALIZE_TOSTRING, val);
            return val;
        } catch (Exception e) {
            log.error(ReportsConstants.LOG_NORMALIZE_ERROR, value,
                    value != null ? value.getClass().getSimpleName() : ReportsConstants.NULL_STRING, e.getMessage(),
                    e);
            throw e;
        }
    }
}

