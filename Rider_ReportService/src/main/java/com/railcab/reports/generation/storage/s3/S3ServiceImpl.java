package com.railcab.reports.generation.storage.s3;

import java.io.*;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import com.amazonaws.services.s3.model.*;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.StreamUtils;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import com.amazonaws.ClientConfiguration;
import com.amazonaws.HttpMethod;
import com.amazonaws.auth.AWSStaticCredentialsProvider;
import com.amazonaws.auth.BasicAWSCredentials;
import com.amazonaws.regions.Regions;
import com.amazonaws.services.s3.AmazonS3;
import com.amazonaws.services.s3.AmazonS3ClientBuilder;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.reports.configuration.database.ConnectionPoolManager;
import com.railcab.reports.constants.EnumHelper.CloudVendorEnum;
import com.railcab.reports.constants.EnumHelper.FileStatusEnum;
import com.railcab.reports.constants.EnumHelper.StorageCategoryEnum;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.generation.storage.file.repository.FileUploadMetadataRepository;
import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.exceptions.DatabaseException;
import com.railcab.reports.generation.storage.exception.FileStorageException;
import com.railcab.reports.exceptions.InvalidDataException;
import com.railcab.reports.generation.storage.exception.InvalidFileFormatException;
import com.railcab.reports.exceptions.ResourceNotFoundException;
import com.railcab.reports.exceptions.ServiceOperationException;
import com.railcab.reports.generation.storage.file.model.FileUploadMetadata;
import com.railcab.reports.generation.storage.file.model.FileStorageInfo;
import com.railcab.reports.generation.storage.s3.S3Service;
import com.railcab.reports.util.security.HashUtil;

import lombok.extern.slf4j.Slf4j;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import io.github.resilience4j.timelimiter.annotation.TimeLimiter;

@Slf4j
@Service
public class S3ServiceImpl implements S3Service {

    private final ConnectionPoolManager poolManager;

    private final FileUploadMetadataRepository fileUploadMetadataRepository;

    @Value("${s3.upload.max-concurrent:50}")
    private int maxConcurrentS3Uploads;

    private Semaphore s3UploadSemaphore;

    public S3ServiceImpl(ConnectionPoolManager poolManager,
                         FileUploadMetadataRepository fileUploadMetadataRepository) {
        this.poolManager = poolManager;
        this.fileUploadMetadataRepository = fileUploadMetadataRepository;
    }

    @PostConstruct
    void initS3UploadBulkhead() {
        this.s3UploadSemaphore = new Semaphore(Math.max(1, maxConcurrentS3Uploads));
    }

    private FileStorageInfo getFileStorageInfo(List<FileStorageInfo> fileconf) {
        log.debug(ReportsConstants.LOG_FETCHING_FILE_STORAGE_INFO, fileconf);
        return fileconf.stream().filter(Objects::nonNull).filter(i -> i.getProvider() == StorageCategoryEnum.CLOUD).filter(i -> i.getCloudVendorProvider() == CloudVendorEnum.AWS_S3).findFirst().orElse(null);
    }

    public AmazonS3 getOrCreateS3Client(String productName, FileStorageInfo cfg) {
        String key = ReportsConstants.S3_POOL_KEY_PREFIX + productName + ReportsConstants.S3_POOL_KEY_SEPARATOR + HashUtil.sha256(cfg.getAccessKeyId());
        return poolManager.getOrCreate(key, () -> {
            ClientConfiguration clientConfig = new ClientConfiguration();
            clientConfig.setConnectionTimeout(ReportsConstants.S3_CONNECTION_TIMEOUT_MS);
            clientConfig.setSocketTimeout(ReportsConstants.S3_SOCKET_TIMEOUT_MS);
            clientConfig.setRequestTimeout(0); // disable request timeout for large Payloads
            clientConfig.setMaxConnections(ReportsConstants.S3_MAX_CONNECTIONS); // removed duplicate line
            clientConfig.setConnectionMaxIdleMillis(60_000);
            clientConfig.setConnectionTTL(300_000);
            return AmazonS3ClientBuilder.standard().withRegion(Regions.fromName(cfg.getRegion())).withClientConfiguration(clientConfig).withCredentials(new AWSStaticCredentialsProvider(new BasicAWSCredentials(cfg.getAccessKeyId(), cfg.getSecretKey()))).build();
        });
    }

    @Override
    public String uploadStreamingToS3Multipart(String productName, FileStorageInfo fileStorageInfo, String key, Consumer<OutputStream> writer) {
        AmazonS3 s3 = getOrCreateS3Client(productName, fileStorageInfo);
        String uploadId = null;
        List<PartETag> partETags = new ArrayList<>();
        final int PART_SIZE = 10 * 1024 * 1024; // 10 MB (>= 5MB S3 requirement)
        try {
            InitiateMultipartUploadRequest initReq = new InitiateMultipartUploadRequest(fileStorageInfo.getBucketName(), key);
            uploadId = s3.initiateMultipartUpload(initReq).getUploadId();
            AtomicInteger partNumber = new AtomicInteger(1);
            ByteArrayOutputStream buffer = new ByteArrayOutputStream(PART_SIZE);
            String finalUploadId = uploadId;
            OutputStream streamingOut = new OutputStream() {
                @Override
                public void write(int b) throws IOException {
                    buffer.write(b);
                    uploadIfNeeded(false);
                }

                @Override
                public void write(byte[] b, int off, int len) throws IOException {
                    buffer.write(b, off, len);
                    uploadIfNeeded(false);
                }

                @Override
                public void flush() {
                    // IMPORTANT: NO-OP
                    // Do NOT upload on flush
                }

                @Override
                public void close() throws IOException {
                    // FINAL upload
                    uploadIfNeeded(true);
                }

                private void uploadIfNeeded(boolean force) throws IOException {
                    if (buffer.size() >= PART_SIZE || (force && buffer.size() > 0)) {
                        byte[] bytes = buffer.toByteArray();
                        buffer.reset();
                        UploadPartRequest uploadReq = new UploadPartRequest().withBucketName(fileStorageInfo.getBucketName()).withKey(key).withUploadId(finalUploadId).withPartNumber(partNumber.getAndIncrement()).withInputStream(new ByteArrayInputStream(bytes)).withPartSize(bytes.length);
                        UploadPartResult result = callWithS3UploadPermit(() -> s3.uploadPart(uploadReq));
                        partETags.add(result.getPartETag());
                    }
                }
            };

            // FIX 1: try/finally guarantees close() is always called even if writer throws,
            // so the HTTP connection is always returned to the pool — this was the connection leak.
            try {
                writer.accept(streamingOut);
            } finally {
                streamingOut.close();
            }

            if (partETags.isEmpty()) {
                throw new IllegalStateException("No data written to S3 multipart upload");
            }
            CompleteMultipartUploadRequest completeReq = new CompleteMultipartUploadRequest(fileStorageInfo.getBucketName(), key, uploadId, partETags);
            runWithS3UploadPermit(() -> s3.completeMultipartUpload(completeReq));
            return s3.getUrl(fileStorageInfo.getBucketName(), key).toString();

        } catch (Exception e) {
            if (uploadId != null) {
                // FIX 2: wrapped in try/catch so an abort failure doesn't swallow the original exception
                try {
                    s3.abortMultipartUpload(new AbortMultipartUploadRequest(fileStorageInfo.getBucketName(), key, uploadId));
                } catch (Exception abortEx) {
                    log.warn("Failed to abort multipart upload for key={}: {}", key, abortEx.getMessage());
                }
            }
            throw new RuntimeException("S3 multipart streaming upload failed", e);
        }
    }

    @Override
    @CircuitBreaker(name = ReportsConstants.CB_S3, fallbackMethod = "uploadFileAsyncFallback")
    @TimeLimiter(name = ReportsConstants.TL_S3)
    public CompletableFuture<String> uploadFileAsync(String fileName, CompletableFuture<byte[]> fileFuture, String productName, List<FileStorageInfo> fileconf, Executor taskExecx) {

        Objects.requireNonNull(fileName, ReportsConstants.ERR_FILE_NAME_NULL);
        Objects.requireNonNull(productName, ReportsConstants.ERR_PRODUCT_NAME_NULL);
        Objects.requireNonNull(fileFuture, ReportsConstants.ERR_FILE_FUTURE_NULL);
        return fileFuture.thenApplyAsync(bytes -> {
            try {
                if (bytes == null || bytes.length == 0) {
                    throw new IllegalArgumentException(ReportsConstants.ERR_FILE_BYTES_EMPTY);
                }
                FileStorageInfo fileStorageInfo = getFileStorageInfo(fileconf);
                if (fileStorageInfo == null) {
                    throw new IllegalStateException(ReportsConstants.ERR_NO_VALID_S3_INFO_PREFIX + productName);
                }
                AmazonS3 s3Client = getOrCreateS3Client(productName, getFileStorageInfo(fileconf));
                String filepath = fileStorageInfo.getBucketPath() + fileName;
                ObjectMetadata metadata = new ObjectMetadata();
                metadata.setContentLength(bytes.length);
                metadata.setContentType(detectContentType(fileName));
                log.info(ReportsConstants.LOG_UPLOADING_FILE, fileStorageInfo.getBucketName(), filepath);
                try (ByteArrayInputStream inputStream = new ByteArrayInputStream(bytes)) {
                    runWithS3UploadPermit(() -> s3Client.putObject(fileStorageInfo.getBucketName(), filepath, inputStream, metadata));
                }
                String url = s3Client.getUrl(fileStorageInfo.getBucketName(), filepath).toString();
                log.info(ReportsConstants.LOG_UPLOAD_COMPLETE, fileName, url);
                return url;
            } catch (Exception e) {
                log.error(ReportsConstants.LOG_UPLOAD_FAILED, fileName, productName, e.getMessage(), e);
                throw new CompletionException(e);
            }
        }, taskExecx);
    }

    @Override
    @CircuitBreaker(name = ReportsConstants.CB_S3, fallbackMethod = "uploadStreamAsyncFallback")
    @TimeLimiter(name = ReportsConstants.TL_S3)
    public CompletableFuture<String> uploadStreamAsync(String fileName, InputStream inputStream, long fileSize, String productName, List<FileStorageInfo> fileConf, Executor taskExecx) {

        Objects.requireNonNull(fileName, ReportsConstants.ERR_FILE_NAME_NULL);
        Objects.requireNonNull(productName, ReportsConstants.ERR_PRODUCT_NAME_NULL);
        Objects.requireNonNull(inputStream, ReportsConstants.ERR_INPUT_STREAM_NULL);

        return CompletableFuture.supplyAsync(() -> {
            try {
                FileStorageInfo fileStorageInfo = getFileStorageInfo(fileConf);
                if (fileStorageInfo == null) {
                    throw new IllegalStateException(ReportsConstants.ERR_NO_VALID_S3_INFO_PREFIX + productName);
                }

                AmazonS3 s3Client = getOrCreateS3Client(productName, fileStorageInfo);

                String objectKey = fileStorageInfo.getBucketPath() + fileName;

                ObjectMetadata metadata = new ObjectMetadata();
                metadata.setContentLength(fileSize);
                metadata.setContentType(detectContentType(fileName));

                log.info(ReportsConstants.LOG_UPLOADING_FILE, fileStorageInfo.getBucketName(), objectKey);

                //  STREAM DIRECTLY TO S3
                PutObjectRequest request = new PutObjectRequest(fileStorageInfo.getBucketName(), objectKey, inputStream, metadata);

                runWithS3UploadPermit(() -> s3Client.putObject(request));

                String url = s3Client.getUrl(fileStorageInfo.getBucketName(), objectKey).toString();

                log.info(ReportsConstants.LOG_UPLOAD_COMPLETE, fileName, url);
                return url;

            } catch (Exception e) {
                log.error(ReportsConstants.LOG_UPLOAD_FAILED, fileName, productName, e.getMessage(), e);
                throw new CompletionException(e);
            }
        }, taskExecx);
    }

    @Override
    @Retry(name = ReportsConstants.RETRY_S3)
    @CircuitBreaker(name = ReportsConstants.CB_S3, fallbackMethod = "getByFileNameFallback")
    public ByteArrayOutputStream getByFileName(String filePath, String productName, List<FileStorageInfo> fileconf) throws IOException {
        log.info(ReportsConstants.LOG_FETCHING_FILE, filePath, productName);
        FileStorageInfo fileStorageInfo = getFileStorageInfo(fileconf);
        if (fileStorageInfo == null) {
            log.error(ReportsConstants.LOG_NO_FILE_STORAGE_INFO, productName);
            return null;
        }
        AmazonS3 s3Client = getOrCreateS3Client(productName, getFileStorageInfo(fileconf));
        String bucketPath = fileStorageInfo.getBucketPath() == null ? ReportsConstants.EMPTY_STRING : fileStorageInfo.getBucketPath();
        if (!bucketPath.isEmpty() && !bucketPath.endsWith(ReportsConstants.PATH_SEPARATOR)) {
            bucketPath += ReportsConstants.PATH_SEPARATOR;
        }
        String s3Key = resolveS3Key(filePath, bucketPath);
        if (!s3Client.doesObjectExist(fileStorageInfo.getBucketName(), s3Key)) {
            log.warn(ReportsConstants.LOG_FILE_NOT_FOUND, fileStorageInfo.getBucketName(), s3Key);
            return null;
        }
        try (S3Object s3Object = s3Client.getObject(fileStorageInfo.getBucketName(), s3Key); InputStream inputStream = s3Object.getObjectContent(); ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[ReportsConstants.S3_BUFFER_SIZE];
            int bytesRead;
            while ((bytesRead = inputStream.read(buffer)) != -1) {
                outputStream.write(buffer, 0, bytesRead);
            }
            log.info(ReportsConstants.LOG_FILE_DOWNLOADED, fileStorageInfo.getBucketName(), s3Key);
            return outputStream;
        } catch (Exception e) {
            log.error(ReportsConstants.LOG_DOWNLOAD_FAILED, e.getMessage(), e);
            throw e;
        }
    }

    private String resolveS3Key(String filePath, String bucketPath) throws IOException {
        if (filePath == null || filePath.isBlank()) {
            throw new IOException(ReportsConstants.ERR_FILE_PATH_EMPTY);
        }
        if (filePath.startsWith(ReportsConstants.HTTP_PREFIX)) {
            try {
                URI uri = new URI(filePath);
                String path = uri.getPath();
                return path.startsWith(ReportsConstants.PATH_SEPARATOR) ? path.substring(1) : path;
            } catch (URISyntaxException e) {
                throw new IOException(ReportsConstants.ERR_INVALID_FILE_URL_PREFIX + filePath, e);
            }
        }
        if (filePath.contains(ReportsConstants.PATH_SEPARATOR)) {
            String fileName = filePath.substring(filePath.lastIndexOf(ReportsConstants.PATH_SEPARATOR) + 1);
            return bucketPath + fileName;
        }
        return bucketPath + filePath;
    }

    private String detectContentType(String fileName) {
        if (fileName == null) return ReportsConstants.APPLICATION_OCTET_STREAM;
        if (fileName.endsWith(ReportsConstants.CSV_EXTENSION)) return ReportsConstants.CONTENT_TYPE_TEXT_CSV;
        if (fileName.endsWith(ReportsConstants.XLSX_EXTENSION)) return ReportsConstants.CONTENT_TYPE_XLSX;
        if (fileName.endsWith(ReportsConstants.PDF_EXTENSION)) return ReportsConstants.CONTENT_TYPE_PDF;
        return ReportsConstants.APPLICATION_OCTET_STREAM;
    }
    @Retry(name = ReportsConstants.RETRY_S3)
    @CircuitBreaker(name = ReportsConstants.CB_S3, fallbackMethod = "downloadAsBytesFallback")
    public byte[] downloadAsBytes(String s3Path, String productName, List<FileStorageInfo> fileConf) throws IOException {
        try (InputStream in = getInputStream(s3Path, productName, fileConf)) {
            return in.readAllBytes();
        }
    }

    public InputStream getInputStream(String s3Path, String productName, List<FileStorageInfo> fileConf) {
        FileStorageInfo info = getFileStorageInfo(fileConf);
        AmazonS3 s3 = getOrCreateS3Client(productName, info);
        S3Object object = s3.getObject(info.getBucketName(), resolveKey(s3Path, info));
        return object.getObjectContent(); // caller MUST close
    }

    private String resolveKey(String s3Path, FileStorageInfo info) {

        if (s3Path == null || s3Path.isBlank()) {
            throw new IllegalArgumentException(ReportsConstants.ERR_S3_PATH_EMPTY);
        }

        String bucketPath = info.getBucketPath();
        if (bucketPath == null) {
            bucketPath = ReportsConstants.EMPTY_STRING;
        }
        if (!bucketPath.isEmpty() && !bucketPath.endsWith(ReportsConstants.PATH_SEPARATOR)) {
            bucketPath += ReportsConstants.PATH_SEPARATOR;
        }

        // CASE 1: Full HTTPS URL
        if (s3Path.startsWith(ReportsConstants.HTTP_PREFIX)) {
            try {
                URI uri = new URI(s3Path);
                String path = uri.getPath(); // /Report_module/file.csv

                String key = path.startsWith(ReportsConstants.PATH_SEPARATOR) ? path.substring(1) : path;

                // Remove bucketPath duplication if present
                if (bucketPath.length() > 0 && key.startsWith(bucketPath)) {
                    return key;
                }

                return key;
            } catch (Exception e) {
                throw new IllegalArgumentException(ReportsConstants.ERR_S3_URL_INVALID_PREFIX + s3Path, e);
            }
        }

        // CASE 2: Already full key
        if (!bucketPath.isEmpty() && s3Path.startsWith(bucketPath)) {
            return s3Path;
        }

        // CASE 3: Just filename
        return bucketPath + s3Path;
    }

    @Override
    @Retry(name = ReportsConstants.RETRY_S3)
    @CircuitBreaker(name = ReportsConstants.CB_S3, fallbackMethod = "getObjectStreamFallback")
    public InputStream getObjectStream(String s3Path, String productName, List<FileStorageInfo> fileConf) {
        Objects.requireNonNull(s3Path, ReportsConstants.ERR_S3_PATH_NULL);
        Objects.requireNonNull(productName, ReportsConstants.ERR_PRODUCT_NAME_NULL);
        FileStorageInfo info = getFileStorageInfo(fileConf);
        if (info == null) {
            throw new IllegalStateException(ReportsConstants.ERR_NO_VALID_S3_INFO_PREFIX + productName);
        }
        AmazonS3 s3Client = getOrCreateS3Client(productName, info);
        String key = resolveKey(s3Path, info);
        log.info(ReportsConstants.LOG_S3_STREAMING_FILE, info.getBucketName(), key);
        S3Object object = s3Client.getObject(info.getBucketName(), key);
        //  Caller MUST close this stream
        return object.getObjectContent();
    }

    public String uploadStreamingToS3(String productName, FileStorageInfo fileStorageInf, String key, Consumer<OutputStream> writer) {
        try (PipedOutputStream pos = new PipedOutputStream(); PipedInputStream pis = new PipedInputStream(pos, 1024 * 1024)) {
            ObjectMetadata metadata = new ObjectMetadata();
            metadata.setContentType(ReportsConstants.CONTENT_TYPE_OCTET_STREAM);
            PutObjectRequest request = new PutObjectRequest(fileStorageInf.getBucketName(), key, pis, metadata).withSSEAwsKeyManagementParams(new SSEAwsKeyManagementParams());
            AmazonS3 amazonS3 = getOrCreateS3Client(productName, fileStorageInf);
            // Upload in a separate thread and wait
            CompletableFuture<Void> uploadFuture = CompletableFuture.runAsync(() -> {
                runWithS3UploadPermit(() -> amazonS3.putObject(request));
            });
            // Write data to PipedOutputStream in current thread
            writer.accept(pos);
            //  Must close output stream to signal EOF
            pos.close();
            // Wait for S3 upload to finish
            uploadFuture.join();
            // Now the object is guaranteed to exist
            return amazonS3.getUrl(fileStorageInf.getBucketName(), key).toString();
        } catch (Exception e) {
            throw new RuntimeException(ReportsConstants.S3_STREAMING_UPLOAD_FAILED, e);
        }
    }

    public String generatePresignedUrl(String productName, String key, List<FileStorageInfo> fileconf) {
//        Date expiration = Date.from(Instant.now().plusSeconds(120)); // 2 min expiry
//        Date expiration = Date.from(Instant.now().plus(Duration.ofMinutes(120))); // 120 minutes
        Date expiration = Date.from(Instant.now().plus(Duration.ofDays(1))); //  1 day
        GeneratePresignedUrlRequest request = new GeneratePresignedUrlRequest(getFileStorageInfo(fileconf).getBucketName(), key).withMethod(HttpMethod.GET).withExpiration(expiration);
        AmazonS3 s3Client = getOrCreateS3Client(productName, getFileStorageInfo(fileconf));
        URL url = s3Client.generatePresignedUrl(request);
        return url.toString();
    }

    public String extractS3Key(String bucketName, String filePath) {
        if (filePath == null || filePath.isBlank()) {
            throw new IllegalArgumentException(ReportsConstants.ERR_FILE_PATH_NULL_OR_EMPTY);
        }
        String decoded = URLDecoder.decode(filePath, StandardCharsets.UTF_8);
        // Case 1: Full HTTPS S3 URL
        if (decoded.startsWith(ReportsConstants.HTTP_PREFIX)) {
            URI uri = URI.create(decoded);
            String path = uri.getPath(); // /Report_module//DailyReport.xlsx
            return normalize(path);
        }
        // Case 2: s3://bucket/key
        if (decoded.startsWith(ReportsConstants.S3_SCHEME_PREFIX)) {
            String withoutScheme = decoded.substring(ReportsConstants.S3_SCHEME_PREFIX.length());
            return normalize(withoutScheme.substring(withoutScheme.indexOf(ReportsConstants.PATH_SEPARATOR) + 1));
        }
        // Case 3: Already a path
        return normalize(decoded);
    }

    private String normalize(String path) {
        String key = path;
        while (key.startsWith(ReportsConstants.PATH_SEPARATOR)) {
            key = key.substring(1);
        }
        key = key.replaceAll(ReportsConstants.REGEX_MULTIPLE_SLASHES, ReportsConstants.PATH_SEPARATOR); // remove double
        // slashes
        return key;
    }

//

    public FileUploadMetadata storeMultipartFiletoS3(CommonRequestObject request, MultipartFile file, String bucketName, String bucketPath, String region, String accessKey, String secretKey) {
        // ---------- 1. Validate request ----------
        if (request == null || request.getRequestObject() == null) {
            throw new IllegalArgumentException(ReportsConstants.REQUEST_OBJECT_NULL);
        }
        if (file == null || file.isEmpty()) {
            throw new InvalidFileFormatException(ReportsConstants.FILE_NULL_OR_EMPTY);
        }
        // ---------- 2. Extract product name ----------
        Map<String, Object> reqMap;
        try {
            reqMap = new ObjectMapper().convertValue(request.getRequestObject(), new TypeReference<Map<String, Object>>() {
            });
        } catch (IllegalArgumentException ex) {
            throw new InvalidDataException(ReportsConstants.INVALID_REQUEST_PAYLOAD);
        }
        String productName = (String) reqMap.get(ReportsConstants.PRODUCT_NAME);
        if (productName == null || productName.isBlank()) {
            throw new InvalidDataException(ReportsConstants.PRODUCT_NAME_MISSING);
        }
        // ---------- 3. Clean & validate file name ----------
        String fileName = StringUtils.cleanPath(file.getOriginalFilename());
        if (fileName.contains("..")) {
            throw new InvalidFileFormatException(ReportsConstants.INVALID_FILE_PATH + fileName);
        }
        log.info("Uploading file '{}' for product '{}'", fileName, productName);
        try {
            // ---------- 4. Build S3 Client ----------
            ClientConfiguration clientConfig = new ClientConfiguration();
            clientConfig.setConnectionTimeout(ReportsConstants.S3_CONNECTION_TIMEOUT_MS);
            clientConfig.setSocketTimeout(ReportsConstants.S3_SOCKET_TIMEOUT_MS);
            clientConfig.setRequestTimeout(0); // disable timeout for large files
            AmazonS3 s3Client = AmazonS3ClientBuilder.standard().withRegion(Regions.fromName(region)).withCredentials(new AWSStaticCredentialsProvider(new BasicAWSCredentials(accessKey, secretKey))).withClientConfiguration(clientConfig).build();
            // ---------- 5. Prepare S3 Upload ----------
            String objectKey = bucketPath + productName + "/" + fileName;
            ObjectMetadata s3Metadata = new ObjectMetadata();
            s3Metadata.setContentLength(file.getSize());
            s3Metadata.setContentType(Optional.ofNullable(file.getContentType()).orElse(ReportsConstants.CONTENT_TYPE_OCTET_STREAM));
            // ---------- 6. Upload to S3 (STREAMING) ----------
            try (InputStream inputStream = file.getInputStream()) {
                PutObjectRequest putRequest = new PutObjectRequest(bucketName, objectKey, inputStream, s3Metadata);
                runWithS3UploadPermit(() -> s3Client.putObject(putRequest));
            }
            String s3Url = s3Client.getUrl(bucketName, objectKey).toString();
            log.info("File uploaded successfully to S3: {}", s3Url);
            // ---------- 7. Persist metadata ----------
            FileUploadMetadata metadata = new FileUploadMetadata();
            metadata.setProductName(productName);
            metadata.setFileName(fileName);
            metadata.setFilePath(s3Url);
            metadata.setFileStatus(FileStatusEnum.UPLOADED);
            Date now = new Date();
            metadata.setFileUploadedDate(new SimpleDateFormat(ReportsConstants.DATE_FORMAT).format(now));
            metadata.setFileUploadedTime(new SimpleDateFormat(ReportsConstants.TIME_FORMAT).format(now));
            return fileUploadMetadataRepository.save(metadata);
        } catch (IOException ex) {
            throw new FileStorageException(ReportsConstants.FILE_STORE_FAILED + fileName, ex);
        } catch (org.springframework.dao.DataAccessException ex) {
            throw new DatabaseException(ReportsConstants.METADATA_SAVE_FAILED + fileName, ex);
        } catch (Exception ex) {
            throw new ServiceOperationException(ReportsConstants.UNEXPECTED_STORE_ERROR + fileName, ex);
        }
    }

    public MultipartFile loadMultipartFileFromS3(String bucketName, String objectKey, String region, String accessKey, String secretKey) {
        log.info("objectKey...........{}",objectKey);
        if (bucketName == null || bucketName.isBlank() || objectKey == null || objectKey.isBlank()) {
            throw new IllegalArgumentException(ReportsConstants.FILE_NAME_REQUIRED);
        }
        try {
            // ---------- 1. Build S3 Client ----------
            ClientConfiguration clientConfig = new ClientConfiguration();
            clientConfig.setConnectionTimeout(ReportsConstants.S3_CONNECTION_TIMEOUT_MS);
            clientConfig.setSocketTimeout(ReportsConstants.S3_SOCKET_TIMEOUT_MS);
            clientConfig.setRequestTimeout(0);
            AmazonS3 s3Client = AmazonS3ClientBuilder.standard().withRegion(Regions.fromName(region)).withCredentials(new AWSStaticCredentialsProvider(new BasicAWSCredentials(accessKey, secretKey))).withClientConfiguration(clientConfig).build();
            // ---------- 2. Validate object ----------
            log.info("bucketName,  objectKey {} ", objectKey, bucketName);
            if (!s3Client.doesObjectExist(bucketName, objectKey)) {
                throw new ResourceNotFoundException(ReportsConstants.FILE_NOT_FOUND + objectKey);
            }
            // ---------- 3. Read S3 object ----------
            S3Object s3Object = s3Client.getObject(bucketName, objectKey);
            ObjectMetadata metadata = s3Object.getObjectMetadata();

            byte[] fileBytes;
            try (S3ObjectInputStream inputStream = s3Object.getObjectContent()) {
                fileBytes = StreamUtils.copyToByteArray(inputStream);
            }
            // ---------- 4. Prepare MultipartFile ----------
            String fileName = objectKey.substring(objectKey.lastIndexOf('/') + 1);
            String contentType = Optional.ofNullable(metadata.getContentType()).orElse(MediaType.APPLICATION_OCTET_STREAM_VALUE);
            return new InMemoryMultipartFile("file", fileName, contentType, fileBytes);
        } catch (ResourceNotFoundException ex) {
            throw ex;
        } catch (IOException ex) {
            throw new FileStorageException(ReportsConstants.IO_ERROR_MULTIPART + objectKey, ex);
        } catch (Exception ex) {
            throw new FileStorageException(ReportsConstants.UNEXPECTED_MULTIPART_ERROR + objectKey, ex);
        }
    }

    public String extractObjectKeyFromS3Url(String filePath) {
        if (filePath == null || filePath.isBlank()) {
            throw new IllegalArgumentException("filePath cannot be null or empty");
        }
        try {
            URI uri = URI.create(filePath);
            // Path starts with /
            String rawPath = uri.getPath();
            if (rawPath == null || rawPath.length() <= 1) {
                throw new IllegalArgumentException("Invalid S3 file path: " + filePath);
            }
            // Remove leading "/" and decode (%2F, spaces, etc.)
            return URLDecoder.decode(rawPath.substring(1), StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new IllegalArgumentException("Unable to extract S3 object key from: " + filePath, e);
        }
    }

    /**
     * Fetch S3 object size (in bytes) using filename / key / full S3 URL
     * Uses HEAD request (no download)
     */
    @Override
    @Retry(name = ReportsConstants.RETRY_S3)
    @CircuitBreaker(name = ReportsConstants.CB_S3, fallbackMethod = "getS3FileSizeFallback")
    public long getS3FileSize(String s3Path, String productName, List<FileStorageInfo> fileConf) {
        Objects.requireNonNull(s3Path, ReportsConstants.ERR_S3_PATH_NULL);
        Objects.requireNonNull(productName, ReportsConstants.ERR_PRODUCT_NAME_NULL);
        FileStorageInfo info = getFileStorageInfo(fileConf);
        if (info == null) {
            throw new IllegalStateException(ReportsConstants.ERR_NO_VALID_S3_INFO_PREFIX + productName);
        }
        AmazonS3 s3Client = getOrCreateS3Client(productName, info);
        // Reuse your existing robust resolver
        String objectKey = resolveKey(s3Path, info);
        log.info("Fetching S3 file size | bucket={} | key={}", info.getBucketName(), objectKey);
        try {
            ObjectMetadata metadata = s3Client.getObjectMetadata(info.getBucketName(), objectKey);
            long size = metadata.getContentLength();
            log.info("S3 file size resolved | key={} | size={} bytes", objectKey, size);
            return size;
        } catch (AmazonS3Exception e) {
            if (e.getStatusCode() == 404) {
                log.warn("S3 file not found | bucket={} | key={}", info.getBucketName(), objectKey);
            }
            throw e;
        }
    }

    public static String formatFileSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        int exp = (int) (Math.log(bytes) / Math.log(1024));
        return String.format("%.2f %sB", bytes / Math.pow(1024, exp), "KMGTPE".charAt(exp - 1));
    }

    private CompletableFuture<String> uploadFileAsyncFallback(String fileName, CompletableFuture<byte[]> fileFuture,
            String productName, List<FileStorageInfo> fileconf, Executor taskExecx, Throwable ex) {
        return CompletableFuture.failedFuture(
                new ServiceOperationException("S3 upload failed via resilience fallback for file: " + fileName, ex));
    }

    private CompletableFuture<String> uploadStreamAsyncFallback(String fileName, InputStream inputStream, long fileSize,
            String productName, List<FileStorageInfo> fileConf, Executor taskExecx, Throwable ex) {
        return CompletableFuture.failedFuture(
                new ServiceOperationException("S3 stream upload failed via resilience fallback for file: " + fileName, ex));
    }

    private ByteArrayOutputStream getByFileNameFallback(String filePath, String productName,
            List<FileStorageInfo> fileconf, Throwable ex) {
        throw new ServiceOperationException("S3 download failed via resilience fallback for path: " + filePath, ex);
    }

    private byte[] downloadAsBytesFallback(String s3Path, String productName, List<FileStorageInfo> fileConf,
            Throwable ex) {
        throw new ServiceOperationException("S3 byte download failed via resilience fallback for path: " + s3Path, ex);
    }

    private InputStream getObjectStreamFallback(String s3Path, String productName, List<FileStorageInfo> fileConf,
            Throwable ex) {
        throw new ServiceOperationException("S3 object stream failed via resilience fallback for path: " + s3Path, ex);
    }

    private long getS3FileSizeFallback(String s3Path, String productName, List<FileStorageInfo> fileConf,
            Throwable ex) {
        throw new ServiceOperationException("S3 size lookup failed via resilience fallback for path: " + s3Path, ex);
    }
    private void runWithS3UploadPermit(Runnable action) {
        acquireS3UploadPermit();
        try {
            action.run();
        } finally {
            s3UploadSemaphore.release();
        }
    }
    private <T> T callWithS3UploadPermit(java.util.concurrent.Callable<T> action) {
        acquireS3UploadPermit();
        try {
            return action.call();
        } catch (RuntimeException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalStateException("S3 upload operation failed", ex);
        } finally {
            s3UploadSemaphore.release();
        }
    }

    private void acquireS3UploadPermit() {
        try {
            s3UploadSemaphore.acquire();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for S3 upload capacity", ex);
        }
    }
}
