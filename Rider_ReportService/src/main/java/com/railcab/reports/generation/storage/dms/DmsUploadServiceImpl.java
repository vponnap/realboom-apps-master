package com.railcab.reports.generation.storage.dms;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.reports.constants.EnumHelper;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.generation.storage.file.repository.FileUploadMetadataRepository;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.generation.storage.file.model.FileUploadMetadata;
import io.netty.handler.timeout.TimeoutException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.MultipartBodyBuilder;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.client.ExchangeStrategies;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;
import reactor.util.retry.Retry;

import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Map;

@Service
@Slf4j
public class DmsUploadServiceImpl implements DmsUploadService {

    private final WebClient webClient;
    private final ObjectMapper objectMapper;
    private final FileUploadMetadataRepository fileUploadMetadataRepository;

    public DmsUploadServiceImpl(WebClient.Builder webClientBuilder, @Value("${dms.base-url}") String dmsBaseUrl, FileUploadMetadataRepository fileUploadMetadataRepository) {

        int size = 20 * 1024 * 1024;

        ExchangeStrategies strategies = ExchangeStrategies.builder().codecs(codecs -> codecs.defaultCodecs().maxInMemorySize(size)).build();

        this.webClient = webClientBuilder.baseUrl(dmsBaseUrl).exchangeStrategies(strategies).build();

        this.objectMapper = new ObjectMapper();
        this.fileUploadMetadataRepository = fileUploadMetadataRepository;
    }

    @Override
    public CommonResponseObject uploadFile(MultipartFile file, String productName, String fileName) {

        try {
            if (file == null || file.isEmpty()) {
                throw new RuntimeException("File is empty or null");
            }

            String actualFileName = file.getOriginalFilename() != null ? file.getOriginalFilename() : fileName;

            String hash = generateSHA512(file);

            Map<String, Object> object = new HashMap<>();
            object.put("fileName", actualFileName);
            object.put("description", actualFileName);
            object.put("platformId", "ReportsHub");
            object.put("uploadedBy", "system");
            object.put("entityName", productName);
            object.put("moduleName", "ReportsHub");
            object.put("moduleId", "Documents");
            object.put("entityId", "Upload");
            object.put("category", "reports");
            object.put("subCategory", "Reports");
            object.put("changeReason", "SYSTEM_UPLOAD");
            object.put("prefixFolder", "DMS");
            object.put("key", productName);

            Map<String, Object> wrapper = new HashMap<>();
            wrapper.put("object", object);

            MultipartBodyBuilder builder = new MultipartBodyBuilder();
            builder.part("file", file.getResource()).filename(actualFileName).contentType(MediaType.APPLICATION_OCTET_STREAM);

            builder.part("request", objectMapper.writeValueAsString(wrapper)).contentType(MediaType.APPLICATION_JSON);

            builder.part("hash", hash);

            log.info("Uploading file '{}' to DMS", actualFileName);

            String dmsRawResponse = webClient.post().uri("/api/file/upload").contentType(MediaType.MULTIPART_FORM_DATA).accept(MediaType.APPLICATION_JSON).body(BodyInserters.fromMultipartData(builder.build())).retrieve().onStatus(HttpStatusCode::isError, response -> response.bodyToMono(String.class).flatMap(err -> {
                log.error("DMS ERROR RESPONSE: {}", err);
                return Mono.error(new RuntimeException("DMS upload failed: " + err));
            })).bodyToMono(String.class).timeout(Duration.ofSeconds(300)).retryWhen(Retry.backoff(2, Duration.ofSeconds(2)).filter(ex -> ex instanceof TimeoutException)).onErrorResume(ex -> {
                if (ex instanceof java.util.concurrent.TimeoutException) {
                    log.error("DMS TIMEOUT after 300 seconds", ex);
                } else {
                    log.error("DMS failure", ex);
                }
                return Mono.error(new RuntimeException("DMS service not responding", ex));
            }).block();

            // EMPTY CHECK
            if (dmsRawResponse == null || dmsRawResponse.isBlank()) {
                throw new RuntimeException("DMS returned empty response");
            }

            // LOG RAW RESPONSE (VERY IMPORTANT)
            log.info("DMS RAW RESPONSE: {}", dmsRawResponse);

            JsonNode jsonResponse = objectMapper.readTree(dmsRawResponse);

            // SUCCESS CHECK
            boolean success = jsonResponse.path("success").asBoolean(false) || "SUCCESS".equalsIgnoreCase(jsonResponse.path("status").asText());

            if (!success) {
                String errorMsg = jsonResponse.path("message").asText("Unknown DMS error");
                throw new RuntimeException("DMS upload failed: " + errorMsg);
            }

            // SAFE OBJECT EXTRACTION
            JsonNode dmsObject = jsonResponse.has("object") ? jsonResponse.get("object") : jsonResponse;

            FileUploadMetadata metadata = fromDmsResponse(dmsObject, productName);

            fileUploadMetadataRepository.save(metadata);

            log.info("Saved uploaded file metadata: {}", metadata);

            return CommonResponseObject.buildResponse(true, "File uploaded successfully", metadata, 200, Instant.now());

        } catch (Exception e) {

            if (e instanceof InterruptedException || e.getCause() instanceof InterruptedException) {
                Thread.currentThread().interrupt();
                log.warn("Thread interrupted during DMS upload");
            }

            log.error("DMS upload failed", e);

            return CommonResponseObject.buildResponse(false, e.getMessage(), null, 500, Instant.now());
        }
    }

    public String generateSHA512(MultipartFile file) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-512");
        byte[] hashBytes = md.digest(file.getBytes());
        return HexFormat.of().formatHex(hashBytes);
    }

    public FileUploadMetadata fromDmsResponse(JsonNode responseObject, String productName) {

        FileUploadMetadata metadata = new FileUploadMetadata();

        String name = responseObject.path("name").asText();
        String title = responseObject.path("title").asText();
        String versionId = responseObject.path("versionId").asText();

        metadata.setProductName(productName);
        metadata.setFileStatus(EnumHelper.FileStatusEnum.UPLOADED);

        Date now = new Date();

        metadata.setFileUploadedDate(new SimpleDateFormat(ReportsConstants.DATE_FORMAT).format(now));
        metadata.setFileUploadedTime(new SimpleDateFormat(ReportsConstants.TIME_FORMAT).format(now));
        metadata.setFileName(name);
        metadata.setTitle(title);
        metadata.setVersionId(versionId);

        return metadata;
    }
}
