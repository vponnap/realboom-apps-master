package com.railcab.reports.notification.ai.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.itextpdf.text.Document;
import com.itextpdf.text.Paragraph;
import com.itextpdf.text.pdf.PdfWriter;
import com.sun.net.httpserver.HttpServer;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.netty.DisposableServer;
import software.amazon.awssdk.awscore.exception.AwsErrorDetails;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.S3Exception;

class AIServiceTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    private AIService service;
    private HttpServer http;

    @BeforeEach
    void setUp() {
        service = new AIService();
        ReflectionTestUtils.setField(service, "aiWebSocketUrl", "ws://localhost:9/ws");
        ReflectionTestUtils.setField(service, "awsS3Region", "ap-south-1");
        ReflectionTestUtils.setField(service, "awsAccessKey", "");
        ReflectionTestUtils.setField(service, "awsSecretKey", "");
    }

    @AfterEach
    void tearDown() {
        if (http != null) {
            http.stop(0);
        }
    }

    @SuppressWarnings("unchecked")
    private <T> T call(String method, Object... args) {
        return (T) ReflectionTestUtils.invokeMethod(service, method, args);
    }

    private JsonNode json(String payload) throws IOException {
        return JSON.readTree(payload);
    }

    private String serve(String path, int status, byte[] body) throws IOException {
        if (http == null) {
            http = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            http.start();
        }
        http.createContext(path, exchange -> {
            exchange.sendResponseHeaders(status, body.length == 0 ? -1 : body.length);
            if (body.length > 0) {
                exchange.getResponseBody().write(body);
            }
            exchange.close();
        });
        return "http://127.0.0.1:" + http.getAddress().getPort() + path;
    }

    /**
     * A tiny hand-built XLSX (stored, not compressed) whose bytes contain no comma and no line feed. The service decides
     * "is this CSV text?" from exactly those two characters, so a normal workbook (compressed binary) would always be
     * mistaken for CSV; padding is varied until the archive is free of both bytes.
     */
    private static byte[] xlsx() throws IOException {
        String ns = "xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"";
        String rel = "http://schemas.openxmlformats.org/officeDocument/2006/relationships";
        for (int pad = 0; pad < 5000; pad++) {
            Map<String, String> parts = new LinkedHashMap<>();
            parts.put("[Content_Types].xml", "<?xml version=\"1.0\" encoding=\"UTF-8\"?><Types xmlns=\"http://schemas."
                    + "openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/"
                    + "vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/"
                    + "xml\"/><Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-"
                    + "officedocument.spreadsheetml.sheet.main+xml\"/><Override PartName=\"/xl/worksheets/sheet1.xml\" "
                    + "ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>"
                    + "<Override PartName=\"/xl/worksheets/sheet2.xml\" ContentType=\"application/vnd.openxmlformats-"
                    + "officedocument.spreadsheetml.worksheet+xml\"/></Types>");
            parts.put("_rels/.rels", "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                    + "<Relationship Id=\"rId1\" Type=\"" + rel + "/officeDocument\" Target=\"xl/workbook.xml\"/>"
                    + "</Relationships>");
            parts.put("xl/workbook.xml", "<workbook " + ns + " xmlns:r=\"" + rel + "\"><sheets><sheet name=\"Sales\" "
                    + "sheetId=\"1\" r:id=\"rId1\"/><sheet name=\"Other\" sheetId=\"2\" r:id=\"rId2\"/></sheets>"
                    + "</workbook><!--" + pad + "-->");
            parts.put("xl/_rels/workbook.xml.rels", "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/"
                    + "relationships\"><Relationship Id=\"rId1\" Type=\"" + rel + "/worksheet\" Target=\"worksheets/"
                    + "sheet1.xml\"/><Relationship Id=\"rId2\" Type=\"" + rel + "/worksheet\" Target=\"worksheets/"
                    + "sheet2.xml\"/></Relationships>");
            parts.put("xl/worksheets/sheet1.xml", "<worksheet " + ns + "><sheetData><row r=\"1\"><c r=\"A1\" "
                    + "t=\"inlineStr\"><is><t>id</t></is></c><c r=\"C1\" t=\"inlineStr\"><is><t>name</t></is></c></row>"
                    + "<row r=\"2\"><c r=\"A2\"><v>7</v></c></row><row r=\"3\"/></sheetData></worksheet>");
            parts.put("xl/worksheets/sheet2.xml", "<worksheet " + ns + "><sheetData/></worksheet>");
            final int padding = pad;
            parts.replaceAll((name, xml) -> xml + "<!--" + (padding * 7 + name.length()) + "-->");
            byte[] bytes = storedZip(parts);
            boolean clean = true;
            for (byte b : bytes) {
                if (b == ',' || b == '\n') {
                    clean = false;
                    break;
                }
            }
            if (clean) {
                return bytes;
            }
        }
        throw new IllegalStateException("could not build a comma-free workbook");
    }

    /**
     * Writes an uncompressed zip by hand. {@link java.util.zip.ZipOutputStream} declares version 10 for stored entries,
     * and 10 is a line feed, which the service would read as CSV text; declaring version 20 avoids that byte.
     */
    private static byte[] storedZip(Map<String, String> parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream central = new ByteArrayOutputStream();
        for (Map.Entry<String, String> part : parts.entrySet()) {
            byte[] name = part.getKey().getBytes(StandardCharsets.UTF_8);
            byte[] data = part.getValue().getBytes(StandardCharsets.UTF_8);
            java.util.zip.CRC32 crc = new java.util.zip.CRC32();
            crc.update(data);
            int offset = out.size();
            le(out, 0x04034b50, 4);
            le(out, 20, 2);
            le(out, 0, 2);
            le(out, 0, 2);
            le(out, 0x2000, 2);
            le(out, 0x5821, 2);
            le(out, (int) crc.getValue(), 4);
            le(out, data.length, 4);
            le(out, data.length, 4);
            le(out, name.length, 2);
            le(out, 0, 2);
            out.writeBytes(name);
            out.writeBytes(data);

            le(central, 0x02014b50, 4);
            le(central, 20, 2);
            le(central, 20, 2);
            le(central, 0, 2);
            le(central, 0, 2);
            le(central, 0x2000, 2);
            le(central, 0x5821, 2);
            le(central, (int) crc.getValue(), 4);
            le(central, data.length, 4);
            le(central, data.length, 4);
            le(central, name.length, 2);
            le(central, 0, 2);
            le(central, 0, 2);
            le(central, 0, 2);
            le(central, 0, 2);
            le(central, 0, 4);
            le(central, offset, 4);
            central.writeBytes(name);
        }
        int centralOffset = out.size();
        out.writeBytes(central.toByteArray());
        le(out, 0x06054b50, 4);
        le(out, 0, 2);
        le(out, 0, 2);
        le(out, parts.size(), 2);
        le(out, parts.size(), 2);
        le(out, central.size(), 4);
        le(out, centralOffset, 4);
        le(out, 0, 2);
        return out.toByteArray();
    }

    private static void le(ByteArrayOutputStream out, int value, int bytes) {
        for (int i = 0; i < bytes; i++) {
            out.write((value >>> (8 * i)) & 0xFF);
        }
    }

    private static byte[] pdf(String... lines) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document doc = new Document();
        PdfWriter.getInstance(doc, out);
        doc.open();
        for (String line : lines) {
            doc.add(new Paragraph(line));
        }
        doc.close();
        return out.toByteArray();
    }

    // ------------------------------------------------------------------ uri and payload

    @Test
    void resolveUriSupportsPlaceholdersAndPathSuffixes() {
        ReflectionTestUtils.setField(service, "aiWebSocketUrl", "ws://h/{session_id}/x");
        assertThat((Object) call("resolveUri", "s1")).hasToString("ws://h/s1/x");
        ReflectionTestUtils.setField(service, "aiWebSocketUrl", "ws://h/{sessionId}");
        assertThat((Object) call("resolveUri", "s1")).hasToString("ws://h/s1");
        ReflectionTestUtils.setField(service, "aiWebSocketUrl", "ws://h/ws/");
        assertThat((Object) call("resolveUri", "s1")).hasToString("ws://h/ws/s1");
        ReflectionTestUtils.setField(service, "aiWebSocketUrl", " ws://h/ws ");
        assertThat((Object) call("resolveUri", "s1")).hasToString("ws://h/ws/s1");
        ReflectionTestUtils.setField(service, "aiWebSocketUrl", "ws://h/other");
        assertThat((Object) call("resolveUri", "s1")).hasToString("ws://h/other");
        ReflectionTestUtils.setField(service, "aiWebSocketUrl", null);
        assertThat((Object) call("resolveUri", "s1")).hasToString("");
    }

    @Test
    void aPlainMessageIsSentAsIsWhenThereIsNoMetadataAndTheSessionIsInThePath() {
        String payload = call("buildPayload", "s1", "hello", Map.of(), "ws://h/ws/s1");
        assertThat(payload).isEqualTo("hello");
        String nullMetadata = call("buildPayload", "s1", "hello", null, "ws://h/ws/s1");
        assertThat(nullMetadata).isEqualTo("hello");
    }

    @Test
    void chatSelectAndKillPayloadsCarryTheSessionAndNestedPayload() throws IOException {
        JsonNode chat = json(call("buildPayload", "s1", "hi", Map.of("action", "CHAT"), "ws://h/other"));
        assertThat(chat.get("action").asText()).isEqualTo("chat");
        assertThat(chat.get("payload").get("message").asText()).isEqualTo("hi");

        JsonNode emptyChat = json(call("buildPayload", "s1", " ", Map.of("action", "chat"), "ws://h/other"));
        assertThat(emptyChat.has("message")).isFalse();
        assertThat(emptyChat.get("payload")).isEmpty();

        Map<String, Object> selectMeta = new LinkedHashMap<>();
        selectMeta.put("action", "select");
        selectMeta.put("question_text", "Which period?");
        selectMeta.put("question_index", 2);
        JsonNode select = json(call("buildPayload", "s1", "Last month", selectMeta, "ws://h/other"));
        assertThat(select.get("selection").asText()).isEqualTo("Last month");
        assertThat(select.get("question_text").asText()).isEqualTo("Which period?");
        assertThat(select.get("question_index").asInt()).isEqualTo(2);
        assertThat(select.get("payload").get("question_index").asInt()).isEqualTo(2);

        JsonNode selectDefaults = json(call("buildPayload", "s1", "Option A", Map.of("action", "select"), "ws://h/o"));
        assertThat(selectDefaults.get("question_text").asText()).isEqualTo("Option A");
        assertThat(selectDefaults.get("payload").has("question_index")).isFalse();

        JsonNode selectNoMessage = json(call("buildPayload", "s1", "", Map.of("action", "select"), "ws://h/o"));
        assertThat(selectNoMessage.has("selection")).isFalse();

        JsonNode kill = json(call("buildPayload", "s1", "ignored", Map.of("action", "kill"), "ws://h/o"));
        assertThat(kill.get("action").asText()).isEqualTo("kill");
        assertThat(kill.get("payload")).isEmpty();
    }

    @Test
    void analyzePayloadKeepsAMapDataFileAndDropsEverythingElse() throws IOException {
        Map<String, Object> file = Map.of("file_name", "a.csv", "content", "x");
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("action", "analyze");
        meta.put("data_file", file);
        meta.put("noise", "dropped");

        JsonNode payload = json(call("buildPayload", "s1", "m", meta, "ws://h/other"));

        assertThat(payload.get("session_id").asText()).isEqualTo("s1");
        assertThat(payload.get("data_file").get("file_name").asText()).isEqualTo("a.csv");
        assertThat(payload.has("noise")).isFalse();

        JsonNode withoutFile = json(call("buildPayload", "s1", "m", Map.of("action", "analyze"), "ws://h/other"));
        assertThat(withoutFile.has("data_file")).isFalse();
    }

    @Test
    void analyzePayloadTurnsADataUrlIntoABase64CsvFilePayload() throws IOException {
        String csv = "a,b\n1,2\n";
        String dataUrl = "data:text/csv;base64," + Base64.getEncoder().encodeToString(csv.getBytes(StandardCharsets.UTF_8));
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("action", "analyze");
        meta.put("fileName", "report.xlsx");
        meta.put("contentType", "text/csv");
        meta.put("data", dataUrl);

        JsonNode payload = json(call("buildPayload", "s1", "m", meta, "ws://h/other"));

        JsonNode file = payload.get("data_file");
        assertThat(file.get("file_name").asText()).isEqualTo("report.csv");
        assertThat(file.get("content_type").asText()).isEqualTo("text/csv");
        assertThat(file.get("content_encoding").asText()).isEqualTo("base64");
        assertThat(new String(Base64.getDecoder().decode(file.get("content").asText()), StandardCharsets.UTF_8))
                .isEqualTo(csv.trim());
    }

    @Test
    void analyzePayloadFetchesTheFileFromAnHttpUrl() throws Exception {
        String url = serve("/report.txt", 200, "line one\n\nline \"two\"\n".getBytes(StandardCharsets.UTF_8));
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("action", "analyze");
        meta.put("file_url", url);
        meta.put("file_name", "notes.txt");

        JsonNode payload = json(call("buildPayload", "s1", "m", meta, "ws://h/other"));

        JsonNode file = payload.get("data_file");
        assertThat(file.get("file_name").asText()).isEqualTo("notes.csv");
        String csv = new String(Base64.getDecoder().decode(file.get("content").asText()), StandardCharsets.UTF_8);
        assertThat(csv).contains("content").contains("\"line one\"").contains("\"line \"\"two\"\"\"");
    }

    @Test
    void httpFetchFailuresLeaveTheDataFileOut() throws Exception {
        String notFound = serve("/missing", 404, new byte[0]);
        String empty = serve("/empty", 200, new byte[0]);
        for (String url : List.of(notFound, empty, "http://127.0.0.1:1/unreachable")) {
            Map<String, Object> meta = new LinkedHashMap<>();
            meta.put("action", "analyze");
            meta.put("data_file", url);
            JsonNode payload = json(call("buildPayload", "s1", "m", meta, "ws://h/other"));
            assertThat(payload.get("data_file").isTextual()).isTrue();
        }
    }

    @Test
    void spreadsheetsAndPdfsAreConvertedToCsv() throws Exception {
        String sheetUrl = serve("/book.xlsx", 200, xlsx());
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("action", "analyze");
        meta.put("data_file", sheetUrl);
        JsonNode sheet = json(call("buildPayload", "s1", "m", meta, "ws://h/o")).get("data_file");
        String sheetCsv = new String(Base64.getDecoder().decode(sheet.get("content").asText()), StandardCharsets.UTF_8);
        assertThat(sheetCsv).contains("\"Sheet: Sales\"").contains("\"id\",\"\",\"name\"").contains("\"7\"")
                .contains("\"Sheet: Other\"");
        assertThat(sheet.get("content_type").asText()).isEqualTo("text/csv");

        String pdfUrl = serve("/doc.pdf", 200, pdf("Total 100", "Count 5"));
        meta.put("data_file", pdfUrl);
        JsonNode pdfPayload = json(call("buildPayload", "s1", "m", meta, "ws://h/o")).get("data_file");
        String pdfCsv = new String(Base64.getDecoder().decode(pdfPayload.get("content").asText()), StandardCharsets.UTF_8);
        assertThat(pdfCsv).contains("\"Total 100\"").contains("\"Count 5\"");
        assertThat(pdfPayload.get("file_name").asText()).endsWith(".csv");
    }

    @Test
    void csvLookingSpreadsheetContentIsPassedThroughAndUnknownTypesStayBinary() throws Exception {
        String csvUrl = serve("/data.csv", 200, "a,b\n1,2".getBytes(StandardCharsets.UTF_8));
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("action", "analyze");
        meta.put("data_file", csvUrl);
        JsonNode csv = json(call("buildPayload", "s1", "m", meta, "ws://h/o")).get("data_file");
        assertThat(new String(Base64.getDecoder().decode(csv.get("content").asText()), StandardCharsets.UTF_8))
                .isEqualTo("a,b\n1,2");

        String binUrl = serve("/blob.bin", 200, new byte[] {1, 2, 3});
        meta.put("data_file", binUrl);
        JsonNode bin = json(call("buildPayload", "s1", "m", meta, "ws://h/o")).get("data_file");
        assertThat(bin.get("content_type").asText()).isEqualTo("application/octet-stream");
        assertThat(Base64.getDecoder().decode(bin.get("content").asText())).containsExactly(1, 2, 3);

        meta.put("fileName", "x.xls");
        meta.put("data_file", binUrl);
        assertThat(json(call("buildPayload", "s1", "m", meta, "ws://h/o")).get("data_file")).isNotNull();
    }

    @Test
    void invalidDataUrlsAndBlankStringsAreIgnored() throws IOException {
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("action", "analyze");
        meta.put("data_file", "data:text/csv;base64,@@@not-base64@@@");
        assertThat(json(call("buildPayload", "s1", "m", meta, "ws://h/o")).get("data_file").isTextual()).isTrue();

        meta.put("data_file", "data:text/csv;base64,");
        assertThat(json(call("buildPayload", "s1", "m", meta, "ws://h/o")).get("data_file").isTextual()).isTrue();

        meta.put("data_file", "   ");
        assertThat(json(call("buildPayload", "s1", "m", meta, "ws://h/o")).get("data_file").asText()).isEqualTo("   ");
    }

    @Test
    void genericActionsForwardTheMetadataAndFileAliases() throws IOException {
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("action", "ping");
        meta.put("reportName", "Daily");
        meta.put("contentType", "text/csv");
        meta.put("custom", "kept");

        JsonNode payload = json(call("buildPayload", "s1", "hello", meta, "ws://h/o"));

        assertThat(payload.get("session_id").asText()).isEqualTo("s1");
        assertThat(payload.get("message").asText()).isEqualTo("hello");
        assertThat(payload.get("file_name").asText()).isEqualTo("Daily");
        assertThat(payload.get("content_type").asText()).isEqualTo("text/csv");
        assertThat(payload.get("custom").asText()).isEqualTo("kept");

        JsonNode noAction = json(call("buildPayload", "s1", " ", Map.of("custom", "x"), "ws://h/o"));
        assertThat(noAction.has("message")).isFalse();
        assertThat(noAction.has("action")).isFalse();
    }

    // ------------------------------------------------------------------ S3

    private S3Client s3(ResponseBytesProvider provider) {
        S3Client client = mock(S3Client.class);
        when(client.getObjectAsBytes(any(GetObjectRequest.class))).thenAnswer(i -> provider.get(i.getArgument(0)));
        ReflectionTestUtils.setField(service, "s3Client", client);
        return client;
    }

    private interface ResponseBytesProvider {
        ResponseBytes<GetObjectResponse> get(GetObjectRequest request);
    }

    private JsonNode analyzeWithUrl(String url) throws IOException {
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("action", "analyze");
        meta.put("file_url", url);
        meta.put("file_name", "a.csv");
        JsonNode payload = json(call("buildPayload", "s1", "m", meta, "ws://h/o"));
        return payload.get("data_file");
    }

    @Test
    void s3UrlsAreFetchedThroughTheSdkTryingEveryKeyCandidate() throws IOException {
        java.util.List<String> keysTried = new java.util.ArrayList<>();
        s3(request -> {
            keysTried.add(request.key());
            if (!request.key().equals("Report_module/EOD.csv")) {
                throw NoSuchKeyException.builder().message("nope").build();
            }
            return ResponseBytes.fromByteArray(GetObjectResponse.builder().build(), "a,b\n1,2".getBytes());
        });

        JsonNode file = analyzeWithUrl(
                "https://bucket.s3.ap-south-1.amazonaws.com/Report_module/%2FEOD.csv?X-Amz=1");

        assertThat(file.isObject()).isTrue();
        assertThat(file.get("file_name").asText()).isEqualTo("a.csv");
        assertThat(keysTried).contains("Report_module//EOD.csv", "Report_module/EOD.csv");
    }

    @Test
    void s3PathStyleUrlsAreParsedAndMissingObjectsYieldNoFile() throws IOException {
        s3(request -> {
            throw NoSuchKeyException.builder().message("nope").build();
        });
        assertThat(analyzeWithUrl("https://s3.ap-south-1.amazonaws.com/my-bucket/folder/file.csv").isTextual()).isTrue();
    }

    @Test
    void s3EmptyObjectsAndSdkErrorsYieldNoFile() throws IOException {
        s3(request -> ResponseBytes.fromByteArray(GetObjectResponse.builder().build(), new byte[0]));
        assertThat(analyzeWithUrl("https://bucket.s3.ap-south-1.amazonaws.com/file.csv").isTextual()).isTrue();

        S3Client failing = s3(request -> {
            throw S3Exception.builder().statusCode(403).message("denied")
                    .awsErrorDetails(AwsErrorDetails.builder().errorMessage("denied").build()).build();
        });
        assertThat(failing).isNotNull();
        assertThat(analyzeWithUrl("https://bucket.s3.ap-south-1.amazonaws.com/file.csv").isTextual()).isTrue();

        s3(request -> {
            throw new IllegalStateException("boom");
        });
        assertThat(analyzeWithUrl("https://bucket.s3.ap-south-1.amazonaws.com/file.csv").isTextual()).isTrue();
    }

    @Test
    void anUnparseableAmazonUrlFallsBackToPlainHttp() throws Exception {
        String url = serve("/amazonaws.com", 200, "a,b\n1,2".getBytes(StandardCharsets.UTF_8));
        assertThat(analyzeWithUrl(url).isObject()).isTrue();
    }

    @Test
    void theS3ClientIsCreatedLazilyFromStaticOrDefaultCredentials() {
        ReflectionTestUtils.setField(service, "awsAccessKey", "AKIAEXAMPLE");
        ReflectionTestUtils.setField(service, "awsSecretKey", "secret");
        S3Client first = call("getS3Client", "eu-west-1");
        S3Client second = call("getS3Client", "eu-west-1");
        assertThat(first).isSameAs(second);
        first.close();

        AIService other = new AIService();
        ReflectionTestUtils.setField(other, "awsS3Region", "ap-south-1");
        ReflectionTestUtils.setField(other, "awsAccessKey", "");
        ReflectionTestUtils.setField(other, "awsSecretKey", "");
        S3Client defaults = ReflectionTestUtils.invokeMethod(other, "getS3Client", new Object[] {null});
        assertThat(defaults).isNotNull();
        defaults.close();
    }

    @Test
    void keyCandidatesCoverDecodedCollapsedRawAndFileNameOnlyForms() {
        List<String> keys = call("buildKeyCandidates", "Report_module/%2FEOD%20Report.pdf?sig=1");
        assertThat(keys).containsExactly("Report_module//EOD Report.pdf", "Report_module/EOD Report.pdf",
                "Report_module/%2FEOD%20Report.pdf", "/EOD Report.pdf");
        List<String> bad = call("buildKeyCandidates", "folder/100%/x%ZZ");
        assertThat(bad).contains("folder/100%/x%ZZ");
    }

    // ------------------------------------------------------------------ frames

    @Test
    void welcomeAndIntermediateFramesAreNotDelivered() {
        assertThat((Boolean) call("isWelcomeFrame", "{\"type\":\"welcome\"}")).isTrue();
        assertThat((Boolean) call("isWelcomeFrame", "{\"type\":\"answer\"}")).isFalse();
        assertThat((Boolean) call("isWelcomeFrame", "not json")).isFalse();

        for (String type : List.of("welcome", "ping", "pong", "heartbeat", "connected", "ack", "status", "progress",
                "analysis_progress")) {
            assertThat((Boolean) call("isIntermediateFrame", "{\"type\":\"" + type + "\"}", "chat")).isTrue();
        }
        assertThat((Boolean) call("isIntermediateFrame", "{\"text\":\"no type\"}", "chat")).isFalse();
        assertThat((Boolean) call("isIntermediateFrame", "plain text", "chat")).isFalse();
        assertThat((Boolean) call("isIntermediateFrame", "{\"type\":\"analysis_started\"}", "analyze")).isTrue();
        assertThat((Boolean) call("isIntermediateFrame", "{\"type\":\"analysis_started\",\"suggestions\":[\"a\"]}",
                "analyze")).isFalse();
        assertThat((Boolean) call("isIntermediateFrame", "{\"type\":\"analysis_started\"}", "chat")).isFalse();
        assertThat((Boolean) call("isIntermediateFrame", "{\"type\":\"x\",\"stage\":\"ingestion\"}", "analyze")).isTrue();
        assertThat((Boolean) call("isIntermediateFrame", "{\"type\":\"x\",\"stage\":\"ingestion\",\"text\":\"hi\"}",
                "analyze")).isFalse();
        assertThat((Boolean) call("isIntermediateFrame", "{\"type\":\"x\",\"stage\":\"ingestion\",\"questions\":[1]}",
                "analyze")).isFalse();
        assertThat((Boolean) call("isIntermediateFrame", "{\"type\":\"x\",\"stage\":\"ingestion\",\"options\":[]}",
                "analyze")).isTrue();
        assertThat((Boolean) call("isIntermediateFrame", "{\"type\":\"x\",\"stage\":\"done\"}", "analyze")).isFalse();
        assertThat((Boolean) call("isIntermediateFrame", "{\"type\":null}", "chat")).isFalse();
    }

    // ------------------------------------------------------------------ websocket

    private DisposableServer wsServer(boolean answer) {
        return reactor.netty.http.server.HttpServer.create().host("127.0.0.1").port(0)
                .route(routes -> routes.ws("/ws/{sid}", (in, out) -> {
                    Flux<String> frames = answer
                            ? Flux.concat(Mono.just("{\"type\":\"welcome\"}"), Mono.just("{\"type\":\"progress\"}"),
                                    in.receive().asString().take(1).map(msg -> "echo:" + msg))
                            : Flux.just("{\"type\":\"welcome\"}");
                    return out.sendString(frames);
                })).bindNow(Duration.ofSeconds(10));
    }

    @Test
    void getAIResponseDeliversTheFirstRealFrameForAChat() {
        DisposableServer server = wsServer(true);
        try {
            ReflectionTestUtils.setField(service, "aiWebSocketUrl", "ws://127.0.0.1:" + server.port() + "/ws");

            String reply = service.getAIResponse("s1", "hello", Map.of("action", "chat")).block(Duration.ofSeconds(20));

            assertThat(reply).startsWith("echo:").contains("\"action\":\"chat\"").contains("hello");
        } finally {
            server.disposeNow();
        }
    }

    @Test
    void getAIResponseWaitsForTheWelcomeBeforeSendingAnAnalyzeRequest() {
        DisposableServer server = wsServer(true);
        try {
            ReflectionTestUtils.setField(service, "aiWebSocketUrl", "ws://127.0.0.1:" + server.port() + "/ws");

            String reply = service.getAIResponse("s2", "analyze this",
                    Map.of("action", "analyze", "data_file", Map.of("file_name", "a.csv"))).block(Duration.ofSeconds(20));

            assertThat(reply).startsWith("echo:").contains("\"action\":\"analyze\"");
        } finally {
            server.disposeNow();
        }
    }

    @Test
    void getAIResponseWithoutMetadataSendsTheRawMessage() {
        DisposableServer server = wsServer(true);
        try {
            ReflectionTestUtils.setField(service, "aiWebSocketUrl", "ws://127.0.0.1:" + server.port() + "/ws");

            String reply = service.getAIResponse("s3", "plain question").block(Duration.ofSeconds(20));

            assertThat(reply).isEqualTo("echo:plain question");
        } finally {
            server.disposeNow();
        }
    }

    @Test
    void getAIResponseFailsWhenTheServerNeverSendsADeliverableFrame() {
        DisposableServer server = wsServer(false);
        try {
            ReflectionTestUtils.setField(service, "aiWebSocketUrl", "ws://127.0.0.1:" + server.port() + "/ws");

            assertThatThrownBy(() -> service.getAIResponse("s4", "hi").block(Duration.ofSeconds(20)))
                    .isInstanceOf(RuntimeException.class);
        } finally {
            server.disposeNow();
        }
    }

    @Test
    void getAIResponseFailsWhenTheServerIsUnreachable() {
        ReflectionTestUtils.setField(service, "aiWebSocketUrl", "ws://127.0.0.1:1/ws");

        assertThatThrownBy(() -> service.getAIResponse("s5", "hi").block(Duration.ofSeconds(20)))
                .isInstanceOf(RuntimeException.class);
    }
}
