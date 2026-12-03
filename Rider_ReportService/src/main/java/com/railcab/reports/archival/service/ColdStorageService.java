package com.railcab.reports.archival.service;

import com.amazonaws.services.s3.AmazonS3;
import com.amazonaws.services.s3.model.GetObjectRequest;
import com.amazonaws.services.s3.model.ListObjectsV2Request;
import com.amazonaws.services.s3.model.ListObjectsV2Result;
import com.amazonaws.services.s3.model.ObjectMetadata;
import com.amazonaws.services.s3.model.S3Object;
import com.amazonaws.services.s3.model.S3ObjectSummary;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.bson.Document;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.Optional;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

@Service
@RequiredArgsConstructor
@Slf4j
public class ColdStorageService {

    private static final String MANIFEST_COLLECTION = "archival_manifest";
    private static final DateTimeFormatter YM_FORMATTER = DateTimeFormatter.ofPattern("yyyy/MM")
            .withZone(ZoneOffset.UTC);

    @Qualifier("archivalS3Client")
    private final AmazonS3 s3Client;

    @Qualifier("archiveMongoTemplate")
    private final ObjectProvider<MongoTemplate> archiveMongoTemplateProvider;

    private final ObjectMapper objectMapper;

    @Value("${file.s3.bucket}")
    private String bucketName;

    // Archival is optional (archival.enabled, off by default) -- ArchiveMongoConfig doesn't build
    // this bean at all when disabled, so fail with a clear message instead of an NPE.
    private MongoTemplate archiveTemplate() {
        MongoTemplate template = archiveMongoTemplateProvider.getIfAvailable();
        if (template == null) {
            throw new IllegalStateException("Archival is disabled (archival.enabled=false) -- archive database is not configured.");
        }
        return template;
    }

    /**
     * Stores one WARM document in COLD tier.
     * - Payload: gzipped JSON in S3
     * - Index/lookup: manifest row in archive Mongo
     */
    public String storeColdDocument(String collectionName, Document sourceDoc) {
        String documentId = String.valueOf(sourceDoc.get("_id"));
        String manifestId = buildManifestId(collectionName, documentId);

        // Idempotency guard: if manifest already exists, do not upload twice.
        Document existing = archiveTemplate().findById(manifestId, Document.class, MANIFEST_COLLECTION);
        if (existing != null && existing.getString("s3Key") != null) {
            return existing.getString("s3Key");
        }

        Instant now = Instant.now();
        String monthPath = YM_FORMATTER.format(now);
        String safeId = sanitize(documentId);
        String s3Key = "cold/" + collectionName + "/" + monthPath + "/" + safeId + ".json.gz";

        byte[] payload = toGzippedJson(sourceDoc);
        putGzipObject(s3Key, payload);

        // Manifest acts as a fast pointer from (collection,id) -> S3 object key.
        Document manifest = new Document();
        manifest.put("_id", manifestId);
        manifest.put("collectionName", collectionName);
        manifest.put("documentId", documentId);
        manifest.put("tier", "COLD");
        manifest.put("s3Key", s3Key);
        manifest.put("bucket", bucketName);
        manifest.put("archivedAt", now);
        manifest.put("sizeBytes", payload.length);
        manifest.put("retrievalCount", 0L);

        archiveTemplate().save(manifest, MANIFEST_COLLECTION);
        return s3Key;
    }

    /**
     * Reads a COLD document using manifest lookup and updates retrieval metrics.
     */
    public Optional<Document> fetchColdDocument(String collectionName, String documentId) {
        String manifestId = buildManifestId(collectionName, documentId);
        Document manifest = archiveTemplate().findById(manifestId, Document.class, MANIFEST_COLLECTION);
        if (manifest == null) {
            return Optional.empty();
        }

        String s3Key = manifest.getString("s3Key");
        if (s3Key == null || s3Key.isBlank()) {
            return Optional.empty();
        }

        // Payload is stored as compressed JSON in S3.
        Document doc = readGzipObject(s3Key);

        // Track operational usage for cold retrieval monitoring.
        Query q = new Query(Criteria.where("_id").is(manifestId));
        Document updateDoc = new Document("$inc", new Document("retrievalCount", 1))
                .append("$set", new Document("lastRetrievedAt", Instant.now()));
        archiveTemplate().getCollection(MANIFEST_COLLECTION).updateOne(q.getQueryObject(), updateDoc);

        return Optional.of(doc);
    }

    public Optional<Document> fetchColdDocumentByKey(String s3Key) {
        if (s3Key == null || s3Key.isBlank()) {
            return Optional.empty();
        }
        return Optional.of(readGzipObject(s3Key));
    }

    public List<String> listColdKeys(String collectionName, int limit) {
        int boundedLimit = Math.max(1, limit);
        String prefix = "cold/" + collectionName + "/";
        List<String> keys = new ArrayList<>();
        String continuationToken = null;

        while (keys.size() < boundedLimit) {
            ListObjectsV2Request req = new ListObjectsV2Request()
                    .withBucketName(bucketName)
                    .withPrefix(prefix)
                    .withContinuationToken(continuationToken)
                    .withMaxKeys(Math.min(1000, boundedLimit - keys.size()));

            ListObjectsV2Result result = s3Client.listObjectsV2(req);
            for (S3ObjectSummary summary : result.getObjectSummaries()) {
                keys.add(summary.getKey());
                if (keys.size() >= boundedLimit) {
                    break;
                }
            }

            if (!result.isTruncated()) {
                break;
            }
            continuationToken = result.getNextContinuationToken();
        }

        return keys;
    }

    private void putGzipObject(String s3Key, byte[] payload) {
        ObjectMetadata metadata = new ObjectMetadata();
        metadata.setContentLength(payload.length);
        metadata.setContentType("application/json");
        metadata.setContentEncoding("gzip");

        try (InputStream in = new ByteArrayInputStream(payload)) {
            s3Client.putObject(bucketName, s3Key, in, metadata);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed uploading cold archive object to S3", ex);
        }
    }

    private Document readGzipObject(String s3Key) {
        GetObjectRequest req = new GetObjectRequest(bucketName, s3Key);
        try (S3Object obj = s3Client.getObject(req);
             InputStream in = obj.getObjectContent();
             GZIPInputStream gzip = new GZIPInputStream(in)) {
            String json = new String(gzip.readAllBytes(), StandardCharsets.UTF_8);
            Map<String, Object> map = objectMapper.readValue(json, new TypeReference<>() {
            });
            return new Document(map);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed reading cold archive object from S3", ex);
        }
    }

    private byte[] toGzippedJson(Document sourceDoc) {
        try {
            byte[] json = objectMapper.writeValueAsBytes(sourceDoc);
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            try (GZIPOutputStream gzip = new GZIPOutputStream(bos)) {
                gzip.write(json);
            }
            return bos.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Failed serializing archive payload", ex);
        }
    }

    private String buildManifestId(String collectionName, String documentId) {
        return collectionName + "::" + documentId;
    }

    private String sanitize(String value) {
        return value.replaceAll("[^a-zA-Z0-9._-]", "_");
    }
}
