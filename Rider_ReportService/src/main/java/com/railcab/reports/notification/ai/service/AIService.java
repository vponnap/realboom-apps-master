package com.railcab.reports.notification.ai.service;

import com.railcab.reports.constants.ReportsConstants;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.itextpdf.text.pdf.PdfReader;
import com.itextpdf.text.pdf.parser.PdfTextExtractor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.FormulaEvaluator;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.socket.WebSocketMessage;
import org.springframework.web.reactive.socket.client.ReactorNettyWebSocketClient;
import reactor.core.publisher.Mono;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.S3Exception;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.net.URLDecoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@Slf4j
public class AIService {

    // ---------------------------------------------------------------
    // Matches both S3 URL styles:
    //   https://<bucket>.s3.<region>.amazonaws.com/<key>
    //   https://s3.<region>.amazonaws.com/<bucket>/<key>
    // ---------------------------------------------------------------
    private static final Pattern S3_VHOST_PATTERN =
        Pattern.compile("https?://([a-zA-Z0-9._-]+)\\.s3[.-]([a-zA-Z0-9-]+)\\.amazonaws\\.com/(.+)");
    private static final Pattern S3_PATH_PATTERN =
        Pattern.compile("https?://s3[.-]([a-zA-Z0-9-]+)\\.amazonaws\\.com/([a-zA-Z0-9._-]+)/(.+)");

    private final ReactorNettyWebSocketClient client = new ReactorNettyWebSocketClient();
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final HttpClient httpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(15))
        .build();

    @Value("${ai.websocket.url}")
    private String aiWebSocketUrl;

    // ---------------------------------------------------------------
    // AWS config — set in application.properties:
    //   aws.s3.region=ap-south-1
    //   aws.s3.access-key=YOUR_ACCESS_KEY_ID
    //   aws.s3.secret-key=YOUR_SECRET_ACCESS_KEY
    // ---------------------------------------------------------------
    @Value("${file.s3.region:ap-south-1}")
    private String awsS3Region;

    @Value("${file.s3.access-key:}")
    private String awsAccessKey;

    @Value("${file.s3.secret-key:}")
    private String awsSecretKey;

    // Lazy singleton S3 client
    private volatile S3Client s3Client;

    // -----------------------------------------------------------------------
    // Public API
    // -----------------------------------------------------------------------

    public Mono<String> getAIResponse(String sessionId, String message) {
        return getAIResponse(sessionId, message, Collections.emptyMap());
    }

    public Mono<String> getAIResponse(String sessionId, String message, Map<String, Object> metadata) {
        URI uri = resolveUri(sessionId);
        String payload = buildPayload(sessionId, message, metadata, uri.toString());
        String action = metadata == null ? null : asString(metadata.get("action"));
        Duration timeout = "analyze".equalsIgnoreCase(action) ? Duration.ofSeconds(90) : Duration.ofSeconds(30);

        log.info("AI WS INIT -> sessionId={} uri={} message={}", sessionId, uri, message);

        return Mono.create(sink -> client.execute(uri, session -> {
                log.info("AI WS CONNECTED -> sessionId={}", sessionId);

                var incoming = session.receive()
                    .map(WebSocketMessage::getPayloadAsText)
                    .doOnNext(response -> log.info("AI WS RECEIVED -> sessionId={} response={}", sessionId, response))
                    .doOnError(err -> log.error("AI WS RECEIVE ERROR -> sessionId={} error={}", sessionId, err.getMessage(), err))
                    .cache(8);

                Mono<Void> send = buildSendFlow(sessionId, session, payload, action, incoming);

                Mono<Void> receive = incoming
                    .filter(response -> !isWelcomeFrame(response))
                    .filter(response -> !isIntermediateFrame(response, action))
                    .next()
                    .switchIfEmpty(Mono.error(new IllegalStateException("No deliverable AI response received")))
                    .doOnNext(response -> log.info("AI WS DELIVERING -> sessionId={} action={} response={}", sessionId, action, response))
                    .doOnNext(sink::success)
                    .then();

                return send.then(receive);
            })
            .timeout(timeout)
            .doOnError(err -> {
                log.error("AI WS TIMEOUT/ERROR -> sessionId={} error={}", sessionId, err.getMessage(), err);
                sink.error(err);
            })
            .subscribe(
                null,
                err -> {
                    log.error("AI WS FINAL ERROR -> sessionId={} error={}", sessionId, err.getMessage(), err);
                    sink.error(err);
                },
                () -> log.info("AI WS RESPONSE CYCLE COMPLETED -> sessionId={}", sessionId)
            ));
    }

    // -----------------------------------------------------------------------
    // URI / Payload helpers
    // -----------------------------------------------------------------------

    private URI resolveUri(String sessionId) {
        String baseUrl = aiWebSocketUrl == null ? "" : aiWebSocketUrl.trim();
        if (baseUrl.contains("{session_id}")) return URI.create(baseUrl.replace("{session_id}", sessionId));
        if (baseUrl.contains("{sessionId}"))  return URI.create(baseUrl.replace("{sessionId}", sessionId));
        if (baseUrl.endsWith("/ws/"))          return URI.create(baseUrl + sessionId);
        if (baseUrl.endsWith("/ws"))           return URI.create(baseUrl + "/" + sessionId);
        return URI.create(baseUrl);
    }

    private String buildPayload(String sessionId, String message, Map<String, Object> metadata, String resolvedUri) {
        Map<String, Object> safeMetadata = metadata == null ? Collections.emptyMap() : metadata;

        if (safeMetadata.isEmpty() && resolvedUri.endsWith("/" + sessionId)) {
            return message;
        }

        String action = asString(safeMetadata.get("action"));
        if ("analyze".equalsIgnoreCase(action)) {
            return buildAnalyzePayload(sessionId, message, safeMetadata);
        }
        if ("chat".equalsIgnoreCase(action)) {
            return buildChatPayload(sessionId, message);
        }
        if ("select".equalsIgnoreCase(action)) {
            return buildSelectPayload(sessionId, message, safeMetadata);
        }
        if ("kill".equalsIgnoreCase(action)) {
            return buildKillPayload(sessionId);
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("session_id", sessionId);
        safeMetadata.forEach(payload::putIfAbsent);

        if (action != null && !action.isBlank()) payload.put("action", action);
        if (message != null && !message.isBlank()) payload.put("message", message);

        copyIfPresent(payload, "file_name",    safeMetadata, "file_name", "fileName", "reportName");
        copyIfPresent(payload, "content_type", safeMetadata, "content_type", "contentType");
        copyIfPresent(payload, "file_url",     safeMetadata, "file_url", "fileUrl");
        copyIfPresent(payload, "data_file",    safeMetadata, "data_file", "fileContent", "reportData", "file_url", "fileUrl", "data");

        enrichAnalyzePayload(payload);

        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException ex) {
            log.warn("AI WS payload JSON conversion failed, falling back to plain text: {}", ex.getMessage());
            return message;
        }
    }

    private String buildAnalyzePayload(String sessionId, String message, Map<String, Object> safeMetadata) {
        Map<String, Object> analyzeInput = new LinkedHashMap<>();
        analyzeInput.put("session_id", sessionId);
        analyzeInput.put("action", "analyze");
        copyIfPresent(analyzeInput, "file_name",    safeMetadata, "file_name", "fileName", "reportName");
        copyIfPresent(analyzeInput, "content_type", safeMetadata, "content_type", "contentType");
        copyIfPresent(analyzeInput, "file_url",     safeMetadata, "file_url", "fileUrl");
        copyIfPresent(analyzeInput, "data_file",    safeMetadata, "data_file", "fileContent", "reportData", "file_url", "fileUrl", "data");

        enrichAnalyzePayload(analyzeInput);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("session_id", sessionId);
        payload.put("action", "analyze");

        Object dataFile = analyzeInput.get("data_file");
        if (dataFile != null) payload.put("data_file", dataFile);

        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException ex) {
            log.warn("AI WS analyze payload JSON conversion failed, falling back to plain text: {}", ex.getMessage());
            return message;
        }
    }

    private String buildChatPayload(String sessionId, String message) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("session_id", sessionId);
        payload.put("action", "chat");
        if (message != null && !message.isBlank()) {
            payload.put("message", message);
        }

        Map<String, Object> nestedPayload = new LinkedHashMap<>();
        if (message != null && !message.isBlank()) {
            nestedPayload.put("message", message);
        }
        payload.put("payload", nestedPayload);

        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException ex) {
            log.warn("AI WS chat payload JSON conversion failed, falling back to plain text: {}", ex.getMessage());
            return message;
        }
    }

    private String buildSelectPayload(String sessionId, String message, Map<String, Object> safeMetadata) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("session_id", sessionId);
        payload.put("action", "select");
        String questionText = asString(safeMetadata.get("question_text"));
        Object questionIndex = safeMetadata.get("question_index");
        if (message != null && !message.isBlank()) {
            payload.put("message", message);
            payload.put("selection", message);
            payload.put("question", message);
            payload.put("question_text", questionText != null && !questionText.isBlank() ? questionText : message);
        }
        if (questionIndex != null) {
            payload.put("question_index", questionIndex);
        }

        Map<String, Object> nestedPayload = new LinkedHashMap<>();
        if (message != null && !message.isBlank()) {
            nestedPayload.put("message", message);
            nestedPayload.put("selection", message);
            nestedPayload.put("question", message);
            nestedPayload.put("question_text", questionText != null && !questionText.isBlank() ? questionText : message);
        }
        if (questionIndex != null) {
            nestedPayload.put("question_index", questionIndex);
        }
        payload.put("payload", nestedPayload);

        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException ex) {
            log.warn("AI WS select payload JSON conversion failed, falling back to plain text: {}", ex.getMessage());
            return message;
        }
    }

    private String buildKillPayload(String sessionId) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("session_id", sessionId);
        payload.put("action", "kill");
        payload.put("payload", new LinkedHashMap<>());

        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException ex) {
            log.warn("AI WS kill payload JSON conversion failed: {}", ex.getMessage());
            return "{\"action\":\"kill\",\"payload\":{}}";
        }
    }

    // -----------------------------------------------------------------------
    // Enrich / fetch logic
    // -----------------------------------------------------------------------

    private void enrichAnalyzePayload(Map<String, Object> payload) {
        String action = asString(payload.get("action"));
        if (!"analyze".equalsIgnoreCase(action)) return;

        String fileName    = asString(payload.get("file_name"));
        String contentType = asString(payload.get("content_type"));
        String fileUrl     = asString(payload.get("file_url"));
        Object dataFileValue = payload.get("data_file");

        if (dataFileValue instanceof Map<?, ?>) return;

        if (dataFileValue instanceof String) {
            String dataFileString = (String) dataFileValue;
            if (looksLikeUrl(dataFileString)) {
                Map<String, Object> filePayload = fetchFilePayload(dataFileString, fileName, contentType);
                if (filePayload != null) {
                    payload.put("data_file", filePayload);
                }
                return;
            }
            if (looksLikeDataUrl(dataFileString)) {
                Map<String, Object> filePayload = buildFilePayloadFromDataUrl(dataFileString, fileName, contentType);
                if (filePayload != null) payload.put("data_file", filePayload);
                return;
            }
            if (!dataFileString.isBlank()) return;
        }

        if (dataFileValue == null && looksLikeUrl(fileUrl)) {
            Map<String, Object> filePayload = fetchFilePayload(fileUrl, fileName, contentType);
            if (filePayload != null) {
                payload.put("data_file", filePayload);
            }
        }
    }

    // -----------------------------------------------------------------------
    // fetchFilePayload — routes S3 URLs through AWS SDK, others via HTTP
    // -----------------------------------------------------------------------

    private Map<String, Object> fetchFilePayload(String fileUrl, String fileName, String contentType) {
        if (isS3Url(fileUrl)) {
            return fetchFromS3(fileUrl, fileName, contentType);
        }
        return fetchFromHttp(fileUrl, fileName, contentType);
    }

    // -----------------------------------------------------------------------
    // S3 download via AWS SDK — tries multiple key candidates
    // -----------------------------------------------------------------------

    private boolean isS3Url(String url) {
        return url != null && url.contains("amazonaws.com");
    }

    private Map<String, Object> fetchFromS3(String fileUrl, String fileName, String contentType) {
        try {
            S3Coordinates coords = parseS3Url(fileUrl);
            if (coords == null) {
                log.warn("AI WS S3 URL PARSE FAILED -> url={} falling back to HTTP", fileUrl);
                return fetchFromHttp(fileUrl, fileName, contentType);
            }

            S3Client s3 = getS3Client(coords.region);
            List<String> keyCandidates = buildKeyCandidates(coords.rawKey);

            log.info("AI WS S3 FETCH -> bucket={} region={} candidates={}",
                coords.bucket, coords.region, keyCandidates);

            for (String key : keyCandidates) {
                try {
                    log.info("AI WS S3 TRYING KEY -> key={}", key);
                    ResponseBytes<GetObjectResponse> responseBytes = s3.getObjectAsBytes(
                        GetObjectRequest.builder()
                            .bucket(coords.bucket)
                            .key(key)
                            .build()
                    );
                    byte[] body = responseBytes.asByteArray();
                    if (body != null && body.length > 0) {
                        log.info("AI WS S3 FETCHED -> key={} bytes={}", key, body.length);
                        String effectiveName = (fileName != null && !fileName.isBlank()) ? fileName : key;
                        return buildAnalyzeFilePayload(body, effectiveName, contentType);
                    }
                } catch (NoSuchKeyException nsk) {
                    log.warn("AI WS S3 KEY NOT FOUND -> key={} trying next candidate", key);
                }
            }

            log.error("AI WS S3 FETCH FAILED -> url={} all {} key candidates returned 404",
                fileUrl, keyCandidates.size());
            return null;

        } catch (S3Exception ex) {
            log.error("AI WS S3 FETCH ERROR -> url={} statusCode={} message={}",
                fileUrl, ex.statusCode(), ex.awsErrorDetails().errorMessage());
            return null;
        } catch (Exception ex) {
            log.error("AI WS S3 FETCH UNEXPECTED ERROR -> url={} error={}", fileUrl, ex.getMessage(), ex);
            return null;
        }
    }

    /**
     * Builds an ordered list of S3 key candidates to try, from most-likely to least-likely.
     *
     * For a stored URL like: Report_module/%2FEOD_Report-acqqa-...pdf
     * the real S3 key could be any of:
     *
     *   1. Report_module//EOD_Report-...pdf   <- decoded, double-slash kept  (most likely)
     *   2. Report_module/EOD_Report-...pdf    <- decoded, double-slash collapsed
     *   3. Report_module/%2FEOD_Report-...pdf <- raw (key stored with literal %2F)
     *   4. EOD_Report-...pdf                  <- just the filename (no prefix)
     */
    private List<String> buildKeyCandidates(String rawKey) {
        // LinkedHashSet preserves insertion order and deduplicates automatically
        LinkedHashSet<String> candidates = new LinkedHashSet<>();

        // Strip query string
        String base = rawKey;
        int qIdx = base.indexOf('?');
        if (qIdx >= 0) base = base.substring(0, qIdx);

        // Candidate 1: URL-decoded, double-slash PRESERVED (most common case)
        try {
            String decoded = URLDecoder.decode(base, StandardCharsets.UTF_8);
            candidates.add(decoded);

            // Candidate 2: URL-decoded, double-slash collapsed
            candidates.add(decoded.replace("//", "/"));
        } catch (Exception ex) {
            log.warn("AI WS S3 KEY DECODE WARN -> key={} error={}", base, ex.getMessage());
        }

        // Candidate 3: raw key as-is (key was stored with literal %2F in the name)
        candidates.add(base);

        // Candidate 4: just the filename portion (last segment after any slash)
        String filename = base.substring(base.lastIndexOf('/') + 1);
        if (!filename.isBlank()) {
            try {
                candidates.add(URLDecoder.decode(filename, StandardCharsets.UTF_8));
            } catch (Exception ex) {
                candidates.add(filename);
            }
        }

        return new ArrayList<>(candidates);
    }

    /**
     * Parses S3 virtual-hosted and path-style URLs, returning the raw (un-modified) key.
     *
     * Virtual-hosted: https://bucket-name.s3.ap-south-1.amazonaws.com/path/to/key
     * Path-style:     https://s3.ap-south-1.amazonaws.com/bucket-name/path/to/key
     */
    private S3Coordinates parseS3Url(String url) {
        Matcher vhost = S3_VHOST_PATTERN.matcher(url);
        if (vhost.matches()) {
            return new S3Coordinates(vhost.group(1), vhost.group(3), vhost.group(2));
        }

        Matcher path = S3_PATH_PATTERN.matcher(url);
        if (path.matches()) {
            return new S3Coordinates(path.group(2), path.group(3), path.group(1));
        }

        return null;
    }

    /**
     * Returns a lazy singleton S3Client.
     *
     * Priority:
     *   1. StaticCredentialsProvider  — if aws.s3.access-key / aws.s3.secret-key are in properties
     *   2. DefaultCredentialsProvider — env vars, ~/.aws/credentials, EC2/ECS IAM role
     */
    private S3Client getS3Client(String region) {
        if (s3Client == null) {
            synchronized (this) {
                if (s3Client == null) {
                    String effectiveRegion = (region != null && !region.isBlank()) ? region : awsS3Region;

                    AwsCredentialsProvider credentialsProvider;
                    if (awsAccessKey != null && !awsAccessKey.isBlank()
                        && awsSecretKey != null && !awsSecretKey.isBlank()) {
                        log.info("AI WS S3 CLIENT INIT -> region={} credentials=static", effectiveRegion);
                        credentialsProvider = StaticCredentialsProvider.create(
                            AwsBasicCredentials.create(awsAccessKey, awsSecretKey)
                        );
                    } else {
                        log.info("AI WS S3 CLIENT INIT -> region={} credentials=default-chain", effectiveRegion);
                        credentialsProvider = DefaultCredentialsProvider.create();
                    }

                    s3Client = S3Client.builder()
                        .region(Region.of(effectiveRegion))
                        .credentialsProvider(credentialsProvider)
                        .build();
                }
            }
        }
        return s3Client;
    }

    /** Holds parsed S3 URL components. rawKey is the un-modified path segment. */
    private static class S3Coordinates {
        final String bucket;
        final String rawKey;
        final String region;

        S3Coordinates(String bucket, String rawKey, String region) {
            this.bucket = bucket;
            this.rawKey = rawKey;
            this.region = region;
        }
    }

    // -----------------------------------------------------------------------
    // Plain HTTP download (non-S3 URLs)
    // -----------------------------------------------------------------------

    private Map<String, Object> fetchFromHttp(String fileUrl, String fileName, String contentType) {
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(fileUrl))
                .GET()
                .timeout(Duration.ofSeconds(30))
                .build();

            HttpResponse<byte[]> response = httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                byte[] body = response.body();
                if (body != null && body.length > 0) {
                    log.info("AI WS HTTP FILE FETCHED -> url={} bytes={}", fileUrl, body.length);
                    String effectiveName = (fileName != null && !fileName.isBlank()) ? fileName : fileUrl;
                    return buildAnalyzeFilePayload(body, effectiveName, contentType);
                }
                log.warn("AI WS HTTP FILE FETCH EMPTY -> url={}", fileUrl);
                return null;
            }

            log.warn("AI WS HTTP FILE FETCH FAILED -> url={} status={}", fileUrl, response.statusCode());
            return null;
        } catch (IOException | InterruptedException ex) {
            if (ex instanceof InterruptedException) Thread.currentThread().interrupt();
            log.warn("AI WS HTTP FILE FETCH ERROR -> url={} error={}", fileUrl, ex.getMessage());
            return null;
        } catch (Exception ex) {
            log.warn("AI WS HTTP FILE FETCH UNEXPECTED ERROR -> url={} error={}", fileUrl, ex.getMessage());
            return null;
        }
    }

    // -----------------------------------------------------------------------
    // File payload helpers
    // -----------------------------------------------------------------------

    private Map<String, Object> buildAnalyzeFilePayload(byte[] body, String fileName, String contentType) {
        if (body == null || body.length == 0) return null;

        try {
            if (shouldSendAsCsv(fileName, contentType)) {
                String csvContent = convertFileToCsv(body, fileName, contentType);
                if (csvContent != null && !csvContent.isBlank()) {
                    return buildFilePayload(
                        csvContent.getBytes(StandardCharsets.UTF_8),
                        toCsvFileName(fileName),
                        ReportsConstants.CONTENT_TYPE_TEXT_CSV
                    );
                }
            }
        } catch (Exception ex) {
            log.warn("AI WS CSV PAYLOAD BUILD ERROR -> fileName={} contentType={} error={}",
                fileName, contentType, ex.getMessage());
        }

        return buildFilePayload(body, fileName, contentType);
    }

    private Map<String, Object> buildFilePayload(byte[] body, String fileName, String contentType) {
        if (body == null || body.length == 0) return null;

        Map<String, Object> filePayload = new LinkedHashMap<>();
        filePayload.put("file_name", fileName != null ? fileName : "uploaded-file");
        filePayload.put("content_type", normalizeContentType(fileName, contentType));
        filePayload.put("content_encoding", "base64");
        filePayload.put("content", Base64.getEncoder().encodeToString(body));
        return filePayload;
    }

    private boolean isPdf(String fileName, String contentType) {
        return matchesContentType(contentType, ReportsConstants.CONTENT_TYPE_PDF) || hasExtension(fileName, ReportsConstants.PDF_EXTENSION);
    }

    private boolean isSpreadsheet(String fileName, String contentType) {
        return matchesContentType(contentType, ReportsConstants.CONTENT_TYPE_XLSX)
            || matchesContentType(contentType, "application/vnd.ms-excel")
            || matchesContentType(contentType, ReportsConstants.CONTENT_TYPE_TEXT_CSV)
            || hasExtension(fileName, ReportsConstants.XLSX_EXTENSION)
            || hasExtension(fileName, ".xls")
            || hasExtension(fileName, ReportsConstants.CSV_EXTENSION);
    }

    private boolean isCsv(String fileName, String contentType) {
        return matchesContentType(contentType, ReportsConstants.CONTENT_TYPE_TEXT_CSV) || hasExtension(fileName, ReportsConstants.CSV_EXTENSION);
    }

    private boolean matchesContentType(String contentType, String expected) {
        return contentType != null && contentType.toLowerCase().contains(expected.toLowerCase());
    }

    private boolean hasExtension(String fileName, String extension) {
        return fileName != null && fileName.toLowerCase().endsWith(extension);
    }

    private boolean shouldSendAsCsv(String fileName, String contentType) {
        return isPdf(fileName, contentType) || isSpreadsheet(fileName, contentType)
            || matchesContentType(contentType, "text/plain")
            || hasExtension(fileName, ".txt");
    }

    private String convertFileToCsv(byte[] body, String fileName, String contentType) throws IOException {
        if (isSpreadsheet(fileName, contentType)) return extractSpreadsheetCsv(body);

        String textContent;
        if (isPdf(fileName, contentType)) {
            textContent = extractPdfText(body);
        } else {
            textContent = new String(body, StandardCharsets.UTF_8);
        }
        return convertPlainTextToCsv(textContent);
    }

    private String convertPlainTextToCsv(String textContent) {
        if (textContent == null || textContent.isBlank()) return null;

        StringBuilder csv = new StringBuilder();
        csv.append("content").append(System.lineSeparator());

        String[] lines = textContent.replace("\r", "").split("\n");
        for (String line : lines) {
            String normalized = line == null ? "" : line.trim();
            if (normalized.isEmpty()) continue;
            csv.append(escapeCsvValue(normalized)).append(System.lineSeparator());
        }
        return csv.toString();
    }

    private String extractPdfText(byte[] body) throws IOException {
        PdfReader reader = null;
        try {
            reader = new PdfReader(body);
            StringBuilder text = new StringBuilder();
            int pages = reader.getNumberOfPages();
            for (int page = 1; page <= pages; page++) {
                String pageText = PdfTextExtractor.getTextFromPage(reader, page);
                if (pageText != null && !pageText.isBlank()) {
                    if (text.length() > 0) text.append(System.lineSeparator()).append(System.lineSeparator());
                    text.append(pageText.trim());
                }
            }
            return text.toString();
        } finally {
            if (reader != null) reader.close();
        }
    }

    private String extractSpreadsheetText(byte[] body) throws IOException {
        if (body == null || body.length == 0) return null;
        try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(body))) {
            StringBuilder text = new StringBuilder();
            DataFormatter formatter = new DataFormatter();
            FormulaEvaluator evaluator = workbook.getCreationHelper().createFormulaEvaluator();

            for (int sheetIndex = 0; sheetIndex < workbook.getNumberOfSheets(); sheetIndex++) {
                Sheet sheet = workbook.getSheetAt(sheetIndex);
                if (text.length() > 0) text.append(System.lineSeparator()).append(System.lineSeparator());
                text.append("Sheet: ").append(sheet.getSheetName()).append(System.lineSeparator());

                for (Row row : sheet) {
                    StringBuilder rowText = new StringBuilder();
                    for (Cell cell : row) {
                        String value = formatter.formatCellValue(cell, evaluator);
                        if (!value.isBlank()) {
                            if (rowText.length() > 0) rowText.append('\t');
                            rowText.append(value);
                        }
                    }
                    if (rowText.length() > 0) text.append(rowText).append(System.lineSeparator());
                }
            }
            return text.toString().trim();
        }
    }

    private String extractSpreadsheetCsv(byte[] body) throws IOException {
        if (body == null || body.length == 0) return null;
        if (looksLikeCsvContent(body)) {
            return new String(body, StandardCharsets.UTF_8).trim();
        }
        try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(body))) {
            StringBuilder csv = new StringBuilder();
            DataFormatter formatter = new DataFormatter();
            FormulaEvaluator evaluator = workbook.getCreationHelper().createFormulaEvaluator();

            for (int sheetIndex = 0; sheetIndex < workbook.getNumberOfSheets(); sheetIndex++) {
                Sheet sheet = workbook.getSheetAt(sheetIndex);
                if (csv.length() > 0) csv.append(System.lineSeparator());
                csv.append(escapeCsvValue("Sheet: " + sheet.getSheetName())).append(System.lineSeparator());

                for (Row row : sheet) {
                    boolean hasValue = false;
                    List<String> values = new ArrayList<>();
                    short lastCellNum = row.getLastCellNum();
                    if (lastCellNum < 0) continue;

                    for (int index = 0; index < lastCellNum; index++) {
                        Cell cell = row.getCell(index, Row.MissingCellPolicy.RETURN_BLANK_AS_NULL);
                        String value = cell == null ? "" : formatter.formatCellValue(cell, evaluator);
                        if (!value.isBlank()) hasValue = true;
                        values.add(escapeCsvValue(value));
                    }

                    if (hasValue) {
                        csv.append(String.join(",", values)).append(System.lineSeparator());
                    }
                }
            }
            return csv.toString().trim();
        }
    }

    private boolean looksLikeCsvContent(byte[] body) {
        if (body == null || body.length == 0) return false;
        String content = new String(body, StandardCharsets.UTF_8);
        String normalized = content.replace("\uFEFF", "").trim();
        if (normalized.isEmpty()) return false;
        if (normalized.contains(",")) return true;
        return normalized.contains(System.lineSeparator()) || normalized.contains("\n");
    }

    // -----------------------------------------------------------------------
    // Misc helpers
    // -----------------------------------------------------------------------

    private boolean isWelcomeFrame(String response) {
        try {
            JsonNode payload = objectMapper.readTree(response);
            return "welcome".equalsIgnoreCase(readText(payload, "type"));
        } catch (Exception ex) {
            return false;
        }
    }

    private boolean isIntermediateFrame(String response, String action) {
        try {
            JsonNode payload = objectMapper.readTree(response);
            String type = readText(payload, "type");
            String stage = readText(payload, "stage");

            if (type == null) {
                return false;
            }

            if ("welcome".equalsIgnoreCase(type)
                || "ping".equalsIgnoreCase(type)
                || "pong".equalsIgnoreCase(type)
                || "heartbeat".equalsIgnoreCase(type)
                || "connected".equalsIgnoreCase(type)
                || "ack".equalsIgnoreCase(type)
                || "status".equalsIgnoreCase(type)
                || "progress".equalsIgnoreCase(type)
                || "analysis_progress".equalsIgnoreCase(type)) {
                return true;
            }

            if ("analyze".equalsIgnoreCase(action)
                && "analysis_started".equalsIgnoreCase(type)
                && !hasSuggestions(payload)) {
                return true;
            }

            return "analyze".equalsIgnoreCase(action)
                && "ingestion".equalsIgnoreCase(stage)
                && !hasSuggestions(payload)
                && !hasRenderableReply(payload);
        } catch (Exception ex) {
            return false;
        }
    }

    private boolean hasSuggestions(JsonNode payload) {
        return hasNonEmptyArray(payload, "suggestions")
            || hasNonEmptyArray(payload, "questions")
            || hasNonEmptyArray(payload, "options");
    }

    private boolean hasNonEmptyArray(JsonNode payload, String fieldName) {
        JsonNode node = payload.get(fieldName);
        return node != null && node.isArray() && !node.isEmpty();
    }

    private boolean hasRenderableReply(JsonNode payload) {
        return hasNonBlankText(payload, "text")
            || hasNonBlankText(payload, "response")
            || hasNonBlankText(payload, "reply")
            || hasNonBlankText(payload, "message");
    }

    private boolean hasNonBlankText(JsonNode payload, String fieldName) {
        String value = readText(payload, fieldName);
        return value != null && !value.isBlank();
    }

    private String readText(JsonNode payload, String fieldName) {
        JsonNode node = payload.get(fieldName);
        return node == null || node.isNull() ? null : node.asText();
    }

    private void copyIfPresent(Map<String, Object> target, String targetKey,
                               Map<String, Object> source, String... sourceKeys) {
        for (String sourceKey : sourceKeys) {
            Object value = source.get(sourceKey);
            if (value != null) {
                target.put(targetKey, value);
                return;
            }
        }
    }

    private String asString(Object value) {
        return value == null ? null : value.toString();
    }

    private boolean looksLikeUrl(String value) {
        return value != null && (value.startsWith("http://") || value.startsWith("https://"));
    }

    private boolean looksLikeDataUrl(String value) {
        return value != null && value.startsWith("data:") && value.contains(";base64,");
    }

    private String extractBase64FromDataUrl(String value) {
        int markerIndex = value.indexOf(";base64,");
        if (markerIndex < 0) return value;
        return value.substring(markerIndex + ";base64,".length());
    }

    private Map<String, Object> buildFilePayloadFromDataUrl(String value, String fileName, String contentType) {
        String base64Content = extractBase64FromDataUrl(value);
        if (base64Content == null || base64Content.isBlank()) return null;
        try {
            byte[] body = Base64.getDecoder().decode(base64Content);
            return buildAnalyzeFilePayload(body, fileName, contentType);
        } catch (Exception ex) {
            log.warn("AI WS DATA URL DECODE ERROR -> error={}", ex.getMessage());
            return null;
        }
    }

    private String toCsvFileName(String fileName) {
        if (fileName == null || fileName.isBlank()) return "report.csv";
        int dotIndex = fileName.lastIndexOf('.');
        if (dotIndex <= 0) return fileName + ReportsConstants.CSV_EXTENSION;
        return fileName.substring(0, dotIndex) + ReportsConstants.CSV_EXTENSION;
    }

    private String escapeCsvValue(String value) {
        String safe = value == null ? "" : value.replace("\"", "\"\"");
        return "\"" + safe + "\"";
    }

    private String normalizeContentType(String fileName, String contentType) {
        if (contentType != null && !contentType.isBlank()) return contentType;
        if (hasExtension(fileName, ReportsConstants.PDF_EXTENSION)) return ReportsConstants.CONTENT_TYPE_PDF;
        if (hasExtension(fileName, ReportsConstants.XLSX_EXTENSION)) return ReportsConstants.CONTENT_TYPE_XLSX;
        if (hasExtension(fileName, ".xls")) return "application/vnd.ms-excel";
        if (hasExtension(fileName, ReportsConstants.CSV_EXTENSION)) return ReportsConstants.CONTENT_TYPE_TEXT_CSV;
        return ReportsConstants.CONTENT_TYPE_OCTET_STREAM;
    }

    private Mono<Void> buildSendFlow(String sessionId,
                                     org.springframework.web.reactive.socket.WebSocketSession session,
                                     String payload,
                                     String action,
                                     reactor.core.publisher.Flux<String> incoming) {
        Mono<Void> sendPayload = session.send(Mono.just(session.textMessage(payload)))
            .doOnSubscribe(sub -> log.info("AI WS SENDING -> sessionId={} payload={}", sessionId, payload))
            .doOnError(err -> log.error("AI WS SEND ERROR -> sessionId={} error={}", sessionId, err.getMessage(), err));

        if (!"analyze".equalsIgnoreCase(action)) {
            return sendPayload;
        }

        // Some AI gateways emit a welcome frame first and only process analyze
        // after the client waits for that handshake.
        return incoming
            .filter(this::isWelcomeFrame)
            .next()
            .timeout(Duration.ofSeconds(5))
            .onErrorResume(err -> {
                log.info("AI WS WELCOME WAIT SKIPPED -> sessionId={} reason={}", sessionId, err.getMessage());
                return Mono.empty();
            })
            .then(sendPayload);
    }
}
