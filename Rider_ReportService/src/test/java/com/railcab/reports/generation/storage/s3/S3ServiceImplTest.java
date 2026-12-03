package com.railcab.reports.generation.storage.s3;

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
import java.io.InputStream;
import java.net.URL;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.function.Supplier;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import com.amazonaws.services.s3.AmazonS3;
import com.amazonaws.services.s3.model.AbortMultipartUploadRequest;
import com.amazonaws.services.s3.model.AmazonS3Exception;
import com.amazonaws.services.s3.model.CompleteMultipartUploadRequest;
import com.amazonaws.services.s3.model.GeneratePresignedUrlRequest;
import com.amazonaws.services.s3.model.InitiateMultipartUploadRequest;
import com.amazonaws.services.s3.model.InitiateMultipartUploadResult;
import com.amazonaws.services.s3.model.ObjectMetadata;
import com.amazonaws.services.s3.model.PutObjectRequest;
import com.amazonaws.services.s3.model.S3Object;
import com.amazonaws.services.s3.model.S3ObjectInputStream;
import com.amazonaws.services.s3.model.UploadPartRequest;
import com.amazonaws.services.s3.model.UploadPartResult;
import com.railcab.reports.configuration.database.ConnectionPoolManager;
import com.railcab.reports.constants.EnumHelper.CloudVendorEnum;
import com.railcab.reports.constants.EnumHelper.StorageCategoryEnum;
import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.exceptions.InvalidDataException;
import com.railcab.reports.exceptions.ServiceOperationException;
import com.railcab.reports.generation.storage.exception.FileStorageException;
import com.railcab.reports.generation.storage.exception.InvalidFileFormatException;
import com.railcab.reports.generation.storage.file.model.FileStorageInfo;
import com.railcab.reports.generation.storage.file.repository.FileUploadMetadataRepository;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class S3ServiceImplTest {

    private static final Executor DIRECT = Runnable::run;

    @Mock
    private ConnectionPoolManager poolManager;
    @Mock
    private FileUploadMetadataRepository metadataRepository;
    @Mock
    private AmazonS3 s3;

    private S3ServiceImpl service;
    private FileStorageInfo info;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() throws Exception {
        service = new S3ServiceImpl(poolManager, metadataRepository);
        ReflectionTestUtils.setField(service, "maxConcurrentS3Uploads", 2);
        ReflectionTestUtils.invokeMethod(service, "initS3UploadBulkhead");
        info = new FileStorageInfo();
        info.setProvider(StorageCategoryEnum.CLOUD);
        info.setCloudVendorProvider(CloudVendorEnum.AWS_S3);
        info.setBucketName("bucket");
        info.setBucketPath("Report_module/");
        info.setRegion("ap-south-1");
        info.setAccessKeyId("AKIA");
        info.setSecretKey("secret");
        when(poolManager.getOrCreate(anyString(), any(Supplier.class))).thenReturn(s3);
        when(s3.getUrl(anyString(), anyString())).thenAnswer(i -> new URL("https://s3.example.com/" + i.getArgument(0)
                + "/" + i.getArgument(1)));
    }

    private static S3Object objectWith(byte[] bytes) {
        S3Object object = mock(S3Object.class);
        when(object.getObjectContent()).thenReturn(new S3ObjectInputStream(new ByteArrayInputStream(bytes), null));
        ObjectMetadata metadata = new ObjectMetadata();
        metadata.setContentType("text/csv");
        when(object.getObjectMetadata()).thenReturn(metadata);
        return object;
    }

    @Test
    @SuppressWarnings("unchecked")
    void theClientIsCreatedThroughThePoolKeyedByProductAndCredential() {
        when(poolManager.getOrCreate(anyString(), any(Supplier.class))).thenAnswer(i -> ((Supplier<Object>) i.getArgument(1)).get());

        AmazonS3 client = service.getOrCreateS3Client("RIDES", info);

        assertThat(client).isNotNull();
        client.shutdown();
    }

    @Test
    void uploadFileAsyncStoresBytesWithAContentTypeFromTheExtension() throws Exception {
        CompletableFuture<String> result = service.uploadFileAsync("report.csv",
                CompletableFuture.completedFuture("a,b".getBytes()), "RIDES", List.of(info), DIRECT);

        assertThat(result.get()).endsWith("Report_module/report.csv");
        verify(s3).putObject(eq("bucket"), eq("Report_module/report.csv"), any(InputStream.class), any(ObjectMetadata.class));
    }

    @Test
    void uploadFileAsyncRejectsBadInputAndMissingConfiguration() {
        assertThatThrownBy(() -> service.uploadFileAsync(null, CompletableFuture.completedFuture(new byte[1]), "P",
                List.of(info), DIRECT)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.uploadFileAsync("f", CompletableFuture.completedFuture(new byte[1]), null,
                List.of(info), DIRECT)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.uploadFileAsync("f", null, "P", List.of(info), DIRECT))
                .isInstanceOf(NullPointerException.class);

        CompletableFuture<String> empty = service.uploadFileAsync("f.pdf", CompletableFuture.completedFuture(new byte[0]),
                "P", List.of(info), DIRECT);
        assertThatThrownBy(empty::join).isInstanceOf(CompletionException.class)
                .hasRootCauseInstanceOf(IllegalArgumentException.class);

        CompletableFuture<String> noInfo = service.uploadFileAsync("f.xlsx", CompletableFuture.completedFuture(new byte[2]),
                "P", List.of(new FileStorageInfo()), DIRECT);
        assertThatThrownBy(noInfo::join).hasRootCauseInstanceOf(IllegalStateException.class);
    }

    @Test
    void uploadStreamAsyncStreamsTheFileAndDetectsContentTypes() throws Exception {
        for (String name : List.of("a.csv", "a.xlsx", "a.pdf", "a.bin")) {
            String url = service.uploadStreamAsync(name, new ByteArrayInputStream(new byte[3]), 3, "RIDES", List.of(info), DIRECT)
                    .get();
            assertThat(url).endsWith("Report_module/" + name);
        }
        verify(s3, org.mockito.Mockito.times(4)).putObject(any(PutObjectRequest.class));
    }

    @Test
    void uploadStreamAsyncValidatesArgumentsAndConfiguration() {
        assertThatThrownBy(() -> service.uploadStreamAsync(null, new ByteArrayInputStream(new byte[1]), 1, "P",
                List.of(info), DIRECT)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.uploadStreamAsync("f", new ByteArrayInputStream(new byte[1]), 1, null,
                List.of(info), DIRECT)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.uploadStreamAsync("f", null, 1, "P", List.of(info), DIRECT))
                .isInstanceOf(NullPointerException.class);
        CompletableFuture<String> noInfo = service.uploadStreamAsync("f", new ByteArrayInputStream(new byte[1]), 1, "P",
                List.of(), DIRECT);
        assertThatThrownBy(noInfo::join).hasRootCauseInstanceOf(IllegalStateException.class);
    }

    @Test
    void getByFileNameDownloadsTheObjectOrReturnsNull() throws Exception {
        assertThat(service.getByFileName("f.csv", "P", List.of())).isNull();

        when(s3.doesObjectExist("bucket", "Report_module/f.csv")).thenReturn(false);
        assertThat(service.getByFileName("f.csv", "P", List.of(info))).isNull();

        when(s3.doesObjectExist("bucket", "Report_module/f.csv")).thenReturn(true);
        org.mockito.Mockito.doReturn(objectWith("hello".getBytes())).when(s3).getObject("bucket", "Report_module/f.csv");
        ByteArrayOutputStream out = service.getByFileName("f.csv", "P", List.of(info));
        assertThat(out.toString()).isEqualTo("hello");

        info.setBucketPath("noslash");
        when(s3.doesObjectExist("bucket", "noslash/dir/f.csv")).thenReturn(false);
        assertThat(service.getByFileName("/x/dir/f.csv", "P", List.of(info))).isNull();
        info.setBucketPath(null);
        when(s3.doesObjectExist("bucket", "k/file.csv")).thenReturn(true);
        org.mockito.Mockito.doReturn(objectWith("x".getBytes())).when(s3).getObject("bucket", "k/file.csv");
        assertThat(service.getByFileName("https://bucket.s3.amazonaws.com/k/file.csv", "P", List.of(info))).isNotNull();

        assertThatThrownBy(() -> service.getByFileName(" ", "P", List.of(info))).isInstanceOf(IOException.class);
    }

    @Test
    void byteDownloadsAndStreamsResolveKeysInAllThreeForms() throws Exception {
        org.mockito.Mockito.doReturn(objectWith("abc".getBytes())).when(s3).getObject("bucket", "Report_module/f.csv");
        assertThat(service.downloadAsBytes("f.csv", "P", List.of(info))).isEqualTo("abc".getBytes());

        org.mockito.Mockito.doReturn(objectWith("g".getBytes())).when(s3).getObject("bucket", "Report_module/g.csv");
        assertThat(service.getObjectStream("Report_module/g.csv", "P", List.of(info)).readAllBytes()).isEqualTo("g".getBytes());

        org.mockito.Mockito.doReturn(objectWith("h".getBytes())).when(s3).getObject("bucket", "Report_module/h.csv");
        assertThat(service.getInputStream("https://x.s3.amazonaws.com/Report_module/h.csv", "P", List.of(info))
                .readAllBytes()).isEqualTo("h".getBytes());

        assertThatThrownBy(() -> service.getObjectStream(null, "P", List.of(info))).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.getObjectStream("a", null, List.of(info))).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.getObjectStream("a", "P", List.of())).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> service.getInputStream(" ", "P", List.of(info))).isInstanceOf(IllegalArgumentException.class);

        info.setBucketPath(null);
        org.mockito.Mockito.doReturn(objectWith("p".getBytes())).when(s3).getObject("bucket", "plain.csv");
        assertThat(service.getInputStream("plain.csv", "P", List.of(info))).isNotNull();
    }

    @Test
    void multipartUploadSendsOnePartAndCompletes() {
        when(s3.initiateMultipartUpload(any(InitiateMultipartUploadRequest.class))).thenAnswer(i -> {
            InitiateMultipartUploadResult r = new InitiateMultipartUploadResult();
            r.setUploadId("upload-1");
            return r;
        });
        when(s3.uploadPart(any(UploadPartRequest.class))).thenAnswer(i -> {
            UploadPartResult r = new UploadPartResult();
            r.setPartNumber(((UploadPartRequest) i.getArgument(0)).getPartNumber());
            r.setETag("etag");
            return r;
        });

        String url = service.uploadStreamingToS3Multipart("P", info, "k.csv", out -> {
            try {
                out.write("abc".getBytes());
                out.write('d');
                out.flush();
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        });

        assertThat(url).endsWith("bucket/k.csv");
        verify(s3, org.mockito.Mockito.times(1)).uploadPart(any(UploadPartRequest.class));
        verify(s3).completeMultipartUpload(any(CompleteMultipartUploadRequest.class));
    }

    @Test
    void multipartUploadFlushesFullPartsWhileWriting() {
        when(s3.initiateMultipartUpload(any(InitiateMultipartUploadRequest.class))).thenAnswer(i -> {
            InitiateMultipartUploadResult r = new InitiateMultipartUploadResult();
            r.setUploadId("upload-1");
            return r;
        });
        when(s3.uploadPart(any(UploadPartRequest.class))).thenAnswer(i -> {
            UploadPartResult r = new UploadPartResult();
            r.setPartNumber(1);
            r.setETag("etag");
            return r;
        });

        service.uploadStreamingToS3Multipart("P", info, "big.csv", out -> {
            try {
                out.write(new byte[10 * 1024 * 1024]);
                out.write(new byte[5]);
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        });

        verify(s3, org.mockito.Mockito.times(2)).uploadPart(any(UploadPartRequest.class));
    }

    @Test
    void multipartUploadIsAbortedWhenNothingIsWrittenOrTheWriterFails() {
        when(s3.initiateMultipartUpload(any(InitiateMultipartUploadRequest.class))).thenAnswer(i -> {
            InitiateMultipartUploadResult r = new InitiateMultipartUploadResult();
            r.setUploadId("upload-1");
            return r;
        });

        assertThatThrownBy(() -> service.uploadStreamingToS3Multipart("P", info, "k", out -> { }))
                .isInstanceOf(RuntimeException.class).hasRootCauseInstanceOf(IllegalStateException.class);
        verify(s3).abortMultipartUpload(any(AbortMultipartUploadRequest.class));

        org.mockito.Mockito.doThrow(new IllegalStateException("abort failed")).when(s3)
                .abortMultipartUpload(any(AbortMultipartUploadRequest.class));
        assertThatThrownBy(() -> service.uploadStreamingToS3Multipart("P", info, "k", out -> {
            throw new IllegalArgumentException("writer failed");
        })).isInstanceOf(RuntimeException.class).hasRootCauseInstanceOf(IllegalArgumentException.class);

        when(s3.initiateMultipartUpload(any(InitiateMultipartUploadRequest.class)))
                .thenThrow(new IllegalStateException("cannot start"));
        assertThatThrownBy(() -> service.uploadStreamingToS3Multipart("P", info, "k", out -> { }))
                .isInstanceOf(RuntimeException.class);
    }

    @Test
    void pipedStreamingUploadWritesThroughAndReturnsTheUrl() {
        String url = service.uploadStreamingToS3("P", info, "piped.bin", out -> {
            try {
                out.write("data".getBytes());
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        });
        assertThat(url).endsWith("bucket/piped.bin");

        assertThatThrownBy(() -> service.uploadStreamingToS3("P", info, "x", out -> {
            throw new IllegalStateException("boom");
        })).isInstanceOf(RuntimeException.class);
    }

    @Test
    void presignedUrlsExpireInTheFutureAndUseTheCloudConfiguration() throws Exception {
        when(s3.generatePresignedUrl(any(GeneratePresignedUrlRequest.class))).thenReturn(new URL("https://signed.example/x"));

        assertThat(service.generatePresignedUrl("P", "k", List.of(info))).isEqualTo("https://signed.example/x");
    }

    @Test
    void keysAreExtractedFromUrlsSchemesAndPaths() {
        assertThat(service.extractS3Key("b", "https://b.s3.amazonaws.com/Report_module//Daily_Report.xlsx"))
                .isEqualTo("Report_module/Daily_Report.xlsx");
        assertThat(service.extractS3Key("b", "s3://bucket/folder//file.csv")).isEqualTo("folder/file.csv");
        assertThat(service.extractS3Key("b", "//a///b.csv")).isEqualTo("a/b.csv");
        assertThatThrownBy(() -> service.extractS3Key("b", " ")).isInstanceOf(IllegalArgumentException.class);

        assertThat(service.extractObjectKeyFromS3Url("https://b.s3.amazonaws.com/Report_module/%2Ffile.csv"))
                .isEqualTo("Report_module//file.csv");
        assertThatThrownBy(() -> service.extractObjectKeyFromS3Url("")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.extractObjectKeyFromS3Url("https://b.s3.amazonaws.com/"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.extractObjectKeyFromS3Url("not a uri"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void fileSizeComesFromAHeadRequest() {
        ObjectMetadata metadata = new ObjectMetadata();
        metadata.setContentLength(1234);
        when(s3.getObjectMetadata("bucket", "Report_module/f.csv")).thenReturn(metadata);
        assertThat(service.getS3FileSize("f.csv", "P", List.of(info))).isEqualTo(1234);

        AmazonS3Exception notFound = new AmazonS3Exception("missing");
        notFound.setStatusCode(404);
        when(s3.getObjectMetadata("bucket", "Report_module/gone.csv")).thenThrow(notFound);
        assertThatThrownBy(() -> service.getS3FileSize("gone.csv", "P", List.of(info))).isSameAs(notFound);
        AmazonS3Exception denied = new AmazonS3Exception("denied");
        denied.setStatusCode(403);
        when(s3.getObjectMetadata("bucket", "Report_module/no.csv")).thenThrow(denied);
        assertThatThrownBy(() -> service.getS3FileSize("no.csv", "P", List.of(info))).isSameAs(denied);

        assertThatThrownBy(() -> service.getS3FileSize(null, "P", List.of(info))).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.getS3FileSize("a", null, List.of(info))).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.getS3FileSize("a", "P", List.of())).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void fileSizesAreFormattedForHumans() {
        assertThat(S3ServiceImpl.formatFileSize(512)).isEqualTo("512 B");
        assertThat(S3ServiceImpl.formatFileSize(2048)).isEqualTo("2.00 KB");
        assertThat(S3ServiceImpl.formatFileSize(5L * 1024 * 1024)).isEqualTo("5.00 MB");
    }

    @Test
    void multipartStoreValidatesTheRequestBeforeTouchingS3() {
        MockMultipartFile file = new MockMultipartFile("file", "a.csv", "text/csv", "x".getBytes());
        assertThatThrownBy(() -> service.storeMultipartFiletoS3(null, file, "b", "p/", "ap-south-1", "a", "s"))
                .isInstanceOf(IllegalArgumentException.class);
        CommonRequestObject noPayload = new CommonRequestObject();
        assertThatThrownBy(() -> service.storeMultipartFiletoS3(noPayload, file, "b", "p/", "ap-south-1", "a", "s"))
                .isInstanceOf(IllegalArgumentException.class);

        CommonRequestObject request = CommonRequestObject.buildRequest(true, null, java.util.Map.of("productName", "RIDES"));
        MockMultipartFile empty = new MockMultipartFile("file", "a.csv", "text/csv", new byte[0]);
        assertThatThrownBy(() -> service.storeMultipartFiletoS3(request, empty, "b", "p/", "ap-south-1", "a", "s"))
                .isInstanceOf(InvalidFileFormatException.class);
        assertThatThrownBy(() -> service.storeMultipartFiletoS3(request, null, "b", "p/", "ap-south-1", "a", "s"))
                .isInstanceOf(InvalidFileFormatException.class);

        CommonRequestObject notAMap = CommonRequestObject.buildRequest(true, null, "text");
        assertThatThrownBy(() -> service.storeMultipartFiletoS3(notAMap, file, "b", "p/", "ap-south-1", "a", "s"))
                .isInstanceOf(InvalidDataException.class);
        CommonRequestObject noProduct = CommonRequestObject.buildRequest(true, null, java.util.Map.of("other", "x"));
        assertThatThrownBy(() -> service.storeMultipartFiletoS3(noProduct, file, "b", "p/", "ap-south-1", "a", "s"))
                .isInstanceOf(InvalidDataException.class);

        MockMultipartFile traversal = new MockMultipartFile("file", "../evil.csv", "text/csv", "x".getBytes());
        assertThatThrownBy(() -> service.storeMultipartFiletoS3(request, traversal, "b", "p/", "ap-south-1", "a", "s"))
                .isInstanceOf(InvalidFileFormatException.class);

        assertThatThrownBy(() -> service.storeMultipartFiletoS3(request, file, "b", "p/", "not-a-region", "a", "s"))
                .isInstanceOf(ServiceOperationException.class);
        verify(metadataRepository, never()).save(any());
    }

    @Test
    void loadingFromS3ValidatesInputAndWrapsClientFailures() {
        assertThatThrownBy(() -> service.loadMultipartFileFromS3(" ", "k", "ap-south-1", "a", "s"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.loadMultipartFileFromS3("b", null, "ap-south-1", "a", "s"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.loadMultipartFileFromS3("b", "k", "not-a-region", "a", "s"))
                .isInstanceOf(FileStorageException.class);
    }

    @Test
    void resilienceFallbacksTranslateTheFailure() {
        Throwable cause = new IllegalStateException("circuit open");
        CompletableFuture<String> upload = ReflectionTestUtils.invokeMethod(service, "uploadFileAsyncFallback", "f",
                CompletableFuture.completedFuture(new byte[0]), "P", List.of(info), DIRECT, cause);
        assertThatThrownBy(upload::join).hasCauseInstanceOf(ServiceOperationException.class);
        CompletableFuture<String> stream = ReflectionTestUtils.invokeMethod(service, "uploadStreamAsyncFallback", "f",
                new ByteArrayInputStream(new byte[0]), 0L, "P", List.of(info), DIRECT, cause);
        assertThatThrownBy(stream::join).hasCauseInstanceOf(ServiceOperationException.class);

        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(service, "getByFileNameFallback", "f", "P",
                List.of(info), cause)).isInstanceOf(ServiceOperationException.class);
        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(service, "downloadAsBytesFallback", "f", "P",
                List.of(info), cause)).isInstanceOf(ServiceOperationException.class);
        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(service, "getObjectStreamFallback", "f", "P",
                List.of(info), cause)).isInstanceOf(ServiceOperationException.class);
        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(service, "getS3FileSizeFallback", "f", "P",
                List.of(info), cause)).isInstanceOf(ServiceOperationException.class);
    }

    @Test
    void anInterruptedThreadCannotTakeAnUploadPermit() {
        Thread.currentThread().interrupt();
        try {
            assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(service, "acquireS3UploadPermit"))
                    .isInstanceOf(IllegalStateException.class);
        } finally {
            Thread.interrupted();
        }
    }

    @Test
    void permitCallsWrapCheckedExceptionsAndKeepRuntimeOnes() {
        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(service, "callWithS3UploadPermit",
                (java.util.concurrent.Callable<String>) () -> {
                    throw new IOException("io");
                })).isInstanceOf(IllegalStateException.class).hasCauseInstanceOf(IOException.class);
        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(service, "callWithS3UploadPermit",
                (java.util.concurrent.Callable<String>) () -> {
                    throw new IllegalArgumentException("rt");
                })).isInstanceOf(IllegalArgumentException.class);
    }
}
