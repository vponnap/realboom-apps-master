package com.railcab.reports.archival.service;

import com.railcab.reports.archival.dto.ArchivalSearchRequest;
import com.railcab.reports.archival.dto.ArchivalSearchResponse;
import lombok.RequiredArgsConstructor;
import org.bson.Document;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class ArchivalSearchService {

    @Qualifier("hotMongoTemplate")
    private final ObjectProvider<MongoTemplate> hotMongoTemplateProvider;

    @Qualifier("archiveMongoTemplate")
    private final ObjectProvider<MongoTemplate> archiveMongoTemplateProvider;

    private final ColdStorageService coldStorageService;
    private final ArchivalCorrectionService archivalCorrectionService;

    // Archival is optional (archival.enabled, off by default) -- Hot/ArchiveMongoConfig don't
    // build these beans at all when disabled, so fail with a clear message instead of an NPE.
    private MongoTemplate hotTemplate() {
        MongoTemplate template = hotMongoTemplateProvider.getIfAvailable();
        if (template == null) {
            throw new IllegalStateException("Archival is disabled (archival.enabled=false) -- hot database is not configured.");
        }
        return template;
    }

    private MongoTemplate archiveTemplate() {
        MongoTemplate template = archiveMongoTemplateProvider.getIfAvailable();
        if (template == null) {
            throw new IllegalStateException("Archival is disabled (archival.enabled=false) -- archive database is not configured.");
        }
        return template;
    }

    public ArchivalSearchResponse search(ArchivalSearchRequest request) {
        if (request.getCollectionName() == null || request.getCollectionName().isBlank()) {
            throw new IllegalArgumentException("collectionName is required");
        }

        if (request.getSearchField() == null || request.getSearchField().isBlank()) {
            throw new IllegalArgumentException("searchField is required");
        }

        int page = request.getPage() == null || request.getPage() < 0 ? 0 : request.getPage();
        int size = request.getSize() == null || request.getSize() <= 0 ? 20 : request.getSize();

        String collectionName = request.getCollectionName();
        String searchField = request.getSearchField();
        String searchValue = request.getSearchValue() == null ? "" : request.getSearchValue();

        Criteria matchCriteria = buildSearchCriteria(searchField, searchValue);

        long hotTotal = hotTemplate().count(new Query(matchCriteria), collectionName);

        List<Document> hotDocs = queryTier(hotTemplate(), collectionName, matchCriteria, page, size);

        List<Document> warmDocs = List.of();
        long warmTotal = 0;
        if (Boolean.TRUE.equals(request.getIncludeWarm())) {
            warmTotal = archiveTemplate().count(new Query(matchCriteria), collectionName);
            warmDocs = queryTier(archiveTemplate(), collectionName, matchCriteria, page, size);
        }

        List<Document> coldDocs = List.of();
        long coldTotal = 0;
        if (Boolean.TRUE.equals(request.getIncludeCold())) {
            boolean fullScan = "FULL_S3_SCAN".equalsIgnoreCase(request.getColdSearchMode());
            boolean fullS3Only = "FULL_S3_ONLY".equalsIgnoreCase(request.getColdSearchMode());
            if (fullS3Only) {
                ColdSearchResult coldResult = searchColdByFullS3Only(
                        collectionName,
                        searchField,
                        searchValue,
                        page,
                        size,
                        request.getColdScanLimit());
                coldDocs = coldResult.docs();
                coldTotal = coldResult.total();
            } else if (fullScan) {
                ColdSearchResult coldResult = searchColdByFullS3Scan(
                        collectionName,
                        searchField,
                        searchValue,
                        page,
                        size,
                        request.getColdScanLimit());
                coldDocs = coldResult.docs();
                coldTotal = coldResult.total();
            } else {
                ColdSearchResult coldResult = searchColdByManifest(
                        collectionName,
                        searchValue,
                        page,
                        size,
                        Boolean.TRUE.equals(request.getHydrateCold()));
                coldDocs = coldResult.docs();
                coldTotal = coldResult.total();
            }
        }

        List<Map<String, Object>> merged = mergeAndPaginate(hotDocs, warmDocs, coldDocs, collectionName, page, size);
        long total = hotTotal + warmTotal + coldTotal;

        return ArchivalSearchResponse.builder()
                .total(total)
                .page(page)
                .size(size)
                .results(merged)
                .build();
    }

    private List<Document> queryTier(MongoTemplate template,
                                     String collection,
                                     Criteria criteria,
                                     int page,
                                     int size) {
        Query query = new Query(criteria)
                .with(Sort.by(Sort.Direction.DESC, "_id"))
                .skip((long) page * size)
                .limit(size);
        return template.find(query, Document.class, collection);
    }

    private Criteria buildSearchCriteria(String field, String value) {
        if ("_id".equals(field) || "id".equals(field)) {
            return Criteria.where("_id").regex(value, "i");
        }
        return Criteria.where(field).regex(value, "i");
    }

    private List<Document> hydrateColdDocs(List<Document> manifests, boolean hydrateCold) {
        List<Document> docs = new ArrayList<>();
        for (Document manifest : manifests) {
            String collectionName = manifest.getString("collectionName");
            String documentId = manifest.getString("documentId");
            if (!hydrateCold) {
                Document ref = new Document();
                ref.put("_id", documentId);
                ref.put("_tier", "COLD");
                ref.put("_coldRefOnly", true);
                ref.put("_manifest", manifest);
                docs.add(ref);
                continue;
            }

            Document cold = coldStorageService.fetchColdDocument(collectionName, documentId)
                    .orElse(new Document("_id", documentId));
            docs.add(cold);
        }
        return docs;
    }

    private ColdSearchResult searchColdByManifest(String collectionName,
                                                  String searchValue,
                                                  int page,
                                                  int size,
                                                  boolean hydrateCold) {
        Criteria coldCriteria = Criteria.where("collectionName").is(collectionName)
                .and("documentId").regex(searchValue, "i");
        Query coldQuery = new Query(coldCriteria);
        long coldTotal = archiveTemplate().count(coldQuery, "archival_manifest");

        coldQuery.with(Sort.by(Sort.Direction.DESC, "archivedAt"))
                .skip((long) page * size)
                .limit(size);
        List<Document> manifests = archiveTemplate().find(coldQuery, Document.class, "archival_manifest");
        List<Document> coldDocs = hydrateColdDocs(manifests, hydrateCold);
        return new ColdSearchResult(coldDocs, coldTotal);
    }

    private ColdSearchResult searchColdByFullS3Only(String collectionName,
                                                    String searchField,
                                                    String searchValue,
                                                    int page,
                                                    int size,
                                                    Integer requestedScanLimit) {
        int scanLimit = (requestedScanLimit == null || requestedScanLimit <= 0) ? 5000 : requestedScanLimit;
        List<String> keys = coldStorageService.listColdKeys(collectionName, scanLimit);

        List<Document> matched = new ArrayList<>();
        for (String key : keys) {
            Document cold = coldStorageService.fetchColdDocumentByKey(key).orElse(null);
            if (cold == null) {
                continue;
            }
            if (matchesField(cold, searchField, searchValue)) {
                cold.put("_tier", "COLD");
                cold.put("_coldSearchMode", "FULL_S3_ONLY");
                cold.put("_s3Key", key);
                matched.add(cold);
            }
        }

        long total = matched.size();
        int start = page * size;
        if (start >= matched.size()) {
            return new ColdSearchResult(List.of(), total);
        }
        int end = Math.min(start + size, matched.size());
        return new ColdSearchResult(matched.subList(start, end), total);
    }

    private ColdSearchResult searchColdByFullS3Scan(String collectionName,
                                                    String searchField,
                                                    String searchValue,
                                                    int page,
                                                    int size,
                                                    Integer requestedScanLimit) {
        int scanLimit = (requestedScanLimit == null || requestedScanLimit <= 0) ? 5000 : requestedScanLimit;

        Query manifestQuery = new Query(Criteria.where("collectionName").is(collectionName))
                .with(Sort.by(Sort.Direction.DESC, "archivedAt"))
                .limit(scanLimit);
        List<Document> manifests = archiveTemplate().find(manifestQuery, Document.class, "archival_manifest");

        List<Document> matched = new ArrayList<>();
        for (Document manifest : manifests) {
            String docId = manifest.getString("documentId");
            Document cold = coldStorageService.fetchColdDocument(collectionName, docId)
                    .orElse(null);
            if (cold == null) {
                continue;
            }
            if (matchesField(cold, searchField, searchValue)) {
                cold.put("_tier", "COLD");
                cold.put("_coldSearchMode", "FULL_S3_SCAN");
                matched.add(cold);
            }
        }

        long total = matched.size();
        int start = page * size;
        if (start >= matched.size()) {
            return new ColdSearchResult(List.of(), total);
        }
        int end = Math.min(start + size, matched.size());
        return new ColdSearchResult(matched.subList(start, end), total);
    }

    private boolean matchesField(Document doc, String field, String searchValue) {
        String normalized = searchValue == null ? "" : searchValue.toLowerCase();
        if ("_id".equals(field) || "id".equals(field)) {
            String id = resolveId(doc);
            return id != null && id.toLowerCase().contains(normalized);
        }
        Object val = doc.get(field);
        if (val == null) {
            return false;
        }
        return String.valueOf(val).toLowerCase().contains(normalized);
    }

    private List<Map<String, Object>> mergeAndPaginate(List<Document> hotDocs,
                                                       List<Document> warmDocs,
                                                       List<Document> coldDocs,
                                                       String collection,
                                                       int page,
                                                       int size) {
        Map<String, Document> merged = new LinkedHashMap<>();

        for (Document d : coldDocs) {
            String id = resolveId(d);
            if (id == null) {
                continue;
            }
            d.put("_tier", "COLD");
            merged.put(id, d);
        }

        for (Document d : warmDocs) {
            String id = resolveId(d);
            if (id == null) {
                continue;
            }
            d.put("_tier", "WARM");
            merged.put(id, d);
        }

        for (Document d : hotDocs) {
            String id = resolveId(d);
            if (id == null) {
                continue;
            }
            d.put("_tier", "HOT");
            merged.put(id, d);
        }

        List<Document> docs = new ArrayList<>(merged.values());
        int start = page * size;
        if (start >= docs.size()) {
            return List.of();
        }
        int end = Math.min(start + size, docs.size());

        List<Map<String, Object>> results = new ArrayList<>();
        for (Document source : docs.subList(start, end)) {
            String id = resolveId(source);
            Document corrected = archivalCorrectionService.applyLatestCorrection(collection, id, source);
            results.add(new LinkedHashMap<>(corrected));
        }

        return results;
    }

    private String resolveId(Document doc) {
        Object id = doc.get("_id");
        if (id == null) {
            id = doc.get("id");
        }
        return id != null ? String.valueOf(id) : null;
    }

    private record ColdSearchResult(List<Document> docs, long total) {
    }
}
