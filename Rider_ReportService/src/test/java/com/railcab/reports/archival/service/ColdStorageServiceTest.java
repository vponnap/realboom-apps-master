package com.railcab.reports.archival.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.zip.GZIPOutputStream;

import org.bson.Document;
import org.bson.conversions.Bson;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import com.amazonaws.services.s3.AmazonS3;
import com.amazonaws.services.s3.model.GetObjectRequest;
import com.amazonaws.services.s3.model.ListObjectsV2Request;
import com.amazonaws.services.s3.model.ListObjectsV2Result;
import com.amazonaws.services.s3.model.ObjectMetadata;
import com.amazonaws.services.s3.model.S3Object;
import com.amazonaws.services.s3.model.S3ObjectInputStream;
import com.amazonaws.services.s3.model.S3ObjectSummary;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mongodb.client.MongoCollection;

class ColdStorageServiceTest {

    private AmazonS3 s3;
    private MongoTemplate archive;
    private ColdStorageService service;

    @SuppressWarnings("unchecked")
    @BeforeEach
    void setUp() {
        s3 = mock(AmazonS3.class);
        archive = mock(MongoTemplate.class);
        ObjectProvider<MongoTemplate> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(archive);
        service = new ColdStorageService(s3, provider, new ObjectMapper());
        ReflectionTestUtils.setField(service, "bucketName", "bucket");
    }

    private static byte[] gzip(String json) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (GZIPOutputStream gz = new GZIPOutputStream(out)) {
            gz.write(json.getBytes(StandardCharsets.UTF_8));
        }
        return out.toByteArray();
    }

    private S3Object objectWith(byte[] bytes) {
        S3Object object = mock(S3Object.class);
        when(object.getObjectContent()).thenReturn(new S3ObjectInputStream(new ByteArrayInputStream(bytes), null));
        return object;
    }

    @Test
    void storingUploadsGzippedJsonAndWritesAManifestPointer() {
        when(archive.findById(anyString(), eq(Document.class), eq("archival_manifest"))).thenReturn(null);

        String key = service.storeColdDocument("C001", new Document("_id", "doc/1 x").append("name", "n"));

        assertThat(key).startsWith("cold/C001/").endsWith("/doc_1_x.json.gz");
        ArgumentCaptor<ObjectMetadata> metadata = ArgumentCaptor.forClass(ObjectMetadata.class);
        verify(s3).putObject(eq("bucket"), eq(key), any(ByteArrayInputStream.class), metadata.capture());
        assertThat(metadata.getValue().getContentEncoding()).isEqualTo("gzip");
        ArgumentCaptor<Document> manifest = ArgumentCaptor.forClass(Document.class);
        verify(archive).save(manifest.capture(), eq("archival_manifest"));
        assertThat(manifest.getValue()).containsEntry("_id", "C001::doc/1 x").containsEntry("s3Key", key)
                .containsEntry("tier", "COLD").containsEntry("retrievalCount", 0L);
    }

    @Test
    void storingTwiceDoesNotUploadAgain() {
        Document existing = new Document("s3Key", "cold/C001/2026/01/1.json.gz");
        when(archive.findById("C001::1", Document.class, "archival_manifest")).thenReturn(existing);

        assertThat(service.storeColdDocument("C001", new Document("_id", "1"))).isEqualTo("cold/C001/2026/01/1.json.gz");

        verify(s3, never()).putObject(anyString(), anyString(), any(java.io.InputStream.class), any(ObjectMetadata.class));
    }

    @Test
    void aManifestWithoutAKeyIsReUploaded() {
        when(archive.findById("C001::1", Document.class, "archival_manifest")).thenReturn(new Document("other", 1));

        assertThat(service.storeColdDocument("C001", new Document("_id", "1"))).endsWith("1.json.gz");
        verify(s3).putObject(anyString(), anyString(), any(java.io.InputStream.class), any(ObjectMetadata.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void fetchingReadsTheObjectAndCountsTheRetrieval() throws Exception {
        when(archive.findById("C001::1", Document.class, "archival_manifest"))
                .thenReturn(new Document("s3Key", "cold/C001/1.json.gz"));
        org.mockito.Mockito.doReturn(objectWith(gzip("{\"_id\":\"1\",\"name\":\"n\"}"))).when(s3)
                .getObject(any(GetObjectRequest.class));
        MongoCollection<Document> manifests = mock(MongoCollection.class);
        when(archive.getCollection("archival_manifest")).thenReturn(manifests);

        Optional<Document> doc = service.fetchColdDocument("C001", "1");

        assertThat(doc).isPresent();
        assertThat(doc.get()).containsEntry("name", "n");
        verify(manifests).updateOne(any(Bson.class), any(Bson.class));
    }

    @Test
    void fetchingUnknownOrKeylessManifestsGivesNothing() {
        when(archive.findById("C001::1", Document.class, "archival_manifest")).thenReturn(null);
        assertThat(service.fetchColdDocument("C001", "1")).isEmpty();

        when(archive.findById("C001::2", Document.class, "archival_manifest")).thenReturn(new Document("s3Key", " "));
        assertThat(service.fetchColdDocument("C001", "2")).isEmpty();
        when(archive.findById("C001::3", Document.class, "archival_manifest")).thenReturn(new Document());
        assertThat(service.fetchColdDocument("C001", "3")).isEmpty();
    }

    @Test
    void fetchingByKeyRejectsBlankKeysAndUnreadableObjects() throws Exception {
        assertThat(service.fetchColdDocumentByKey(null)).isEmpty();
        assertThat(service.fetchColdDocumentByKey(" ")).isEmpty();

        org.mockito.Mockito.doReturn(objectWith(gzip("{\"_id\":\"k\"}"))).when(s3).getObject(any(GetObjectRequest.class));
        assertThat(service.fetchColdDocumentByKey("cold/k")).get().satisfies(d -> assertThat(d).containsEntry("_id", "k"));

        org.mockito.Mockito.doReturn(objectWith("not gzip".getBytes())).when(s3).getObject(any(GetObjectRequest.class));
        assertThatThrownBy(() -> service.fetchColdDocumentByKey("cold/bad")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void listingFollowsContinuationTokensUpToTheLimit() {
        ListObjectsV2Result first = mock(ListObjectsV2Result.class);
        ListObjectsV2Result second = mock(ListObjectsV2Result.class);
        S3ObjectSummary a = new S3ObjectSummary();
        a.setKey("cold/C001/a");
        S3ObjectSummary b = new S3ObjectSummary();
        b.setKey("cold/C001/b");
        S3ObjectSummary c = new S3ObjectSummary();
        c.setKey("cold/C001/c");
        when(first.getObjectSummaries()).thenReturn(List.of(a, b));
        when(first.isTruncated()).thenReturn(true);
        when(first.getNextContinuationToken()).thenReturn("token-1");
        when(second.getObjectSummaries()).thenReturn(List.of(c));
        when(second.isTruncated()).thenReturn(false);
        when(s3.listObjectsV2(any(ListObjectsV2Request.class))).thenReturn(first, second);

        assertThat(service.listColdKeys("C001", 10)).containsExactly("cold/C001/a", "cold/C001/b", "cold/C001/c");

        when(s3.listObjectsV2(any(ListObjectsV2Request.class))).thenReturn(first);
        assertThat(service.listColdKeys("C001", 1)).containsExactly("cold/C001/a");
        assertThat(service.listColdKeys("C001", -5)).hasSize(1);
    }

    @Test
    void storageFailsClearlyWhenTheArchiveDatabaseIsNotConfigured() {
        @SuppressWarnings("unchecked")
        ObjectProvider<MongoTemplate> none = mock(ObjectProvider.class);
        ColdStorageService disabled = new ColdStorageService(s3, none, new ObjectMapper());

        assertThatThrownBy(() -> disabled.storeColdDocument("C001", new Document("_id", "1")))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("archive database");
    }
}
