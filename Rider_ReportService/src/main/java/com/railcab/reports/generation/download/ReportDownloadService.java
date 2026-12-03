package com.railcab.reports.generation.download;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.reports.constants.EnumHelper;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.generation.metadata.model.ReportsMetadata;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.generation.storage.file.model.FileStorageInfo;
import com.railcab.reports.generation.storage.s3.S3Service;
import com.railcab.reports.generation.storage.sftp.SFTPService;
import com.railcab.reports.generation.orchestration.ReportGenerationOrchestratorHelperImpl;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.openxml4j.util.ZipSecureFile;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@Slf4j
public class ReportDownloadService implements com.railcab.reports.generation.download.ReportDownloadUseCaseService {

    private final ObjectMapper mapper;
    private final ReportGenerationOrchestratorHelperImpl helperService;
    private final S3Service s3service;
    private final SFTPService sftp;
    private final Map<EnumHelper.StorageCategoryEnum, StorageDownloadHandler> storageDownloadHandlers;

    public ReportDownloadService(ObjectMapper mapper,
                                 ReportGenerationOrchestratorHelperImpl helperService,
                                 S3Service s3service,
                                 SFTPService sftp) {
        this.mapper = mapper;
        this.helperService = helperService;
        this.s3service = s3service;
        this.sftp = sftp;
        this.storageDownloadHandlers = initializeStorageDownloadHandlers();
    }

    public ResponseEntity<?> downloadReport(CommonRequestObject reqobj) {
        try {
            ReportsMetadata metadata = mapper.convertValue(reqobj.getRequestObject(), ReportsMetadata.class);
            String productName = metadata.getProductName();
            EnumHelper.StorageCategoryEnum channel = metadata.getFileStorageChannel();
            String fileName = metadata.getFileName();
            SystemConfiguration systemConfig = helperService.getSystemConfiguration(productName);
            if (systemConfig == null) {
                return helperService.buildNotFoundResponse(ReportsConstants.SYSTEM_CONFIG_NOT_FOUND + productName);
            }
            if (channel == null) {
                return helperService.buildBadRequestResponse(ReportsConstants.COMM_CHANNEL_MISSING + fileName);
            }
            FileStorageInfo conf = helperService.getStorageConfiguration(systemConfig, channel);
            if (conf == null) {
                return helperService.buildNotFoundResponse(ReportsConstants.STORAGE_CONFIG_NOT_FOUND + channel);
            }
            return handleStorageDownload(conf, metadata, systemConfig);
        } catch (Exception e) {
            log.error(ReportsConstants.LOG_ERROR_DOWNLOADING_REPORT, e.getMessage(), e);
            return helperService.buildInternalErrorResponse(ReportsConstants.REPORT_DOWNLOADING_ERROR + e.getMessage());
        }
    }

    private ResponseEntity<?> handleStorageDownload(FileStorageInfo conf, ReportsMetadata metadata,
                                                    SystemConfiguration systemConfig) {
        StorageDownloadHandler handler = storageDownloadHandlers.get(conf.getProvider());
        if (handler == null) {
            return helperService.buildBadRequestResponse(
                    ReportsConstants.UNSUPPORTED_STORAGE_PROVIDER + conf.getProvider());
        }
        return handler.handle(metadata, systemConfig);
    }

    private ResponseEntity<?> handleS3Download(ReportsMetadata metadata, SystemConfiguration systemConfig) {
        String objectKey = helperService.extractS3ObjectKey(metadata.getFilePath());
        String presignedUrl = s3service.generatePresignedUrl(metadata.getProductName(), objectKey,
                systemConfig.getFileStorageInfo());
        Map<String, Object> response = new HashMap<>();
        response.put(ReportsConstants.KEY_PRESIGNED_URL, presignedUrl);
        return ResponseEntity.ok(CommonResponseObject.buildResponse(true, ReportsConstants.URL_GENERATED, response,
                HttpStatus.OK.value(), Instant.now()));
    }

    private ResponseEntity<?> handleSftpDownload(ReportsMetadata metadata, SystemConfiguration systemConfig) {
        ByteArrayResource resource = sftp.downloadFileFromSftp(metadata.getFilePath(), metadata.getProductName(),
                systemConfig.getFileStorageInfo());
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ReportsConstants.CONTENT_DISPOSITION_ATTACHMENT_PREFIX + metadata.getFileName())
                .contentType(MediaType.APPLICATION_OCTET_STREAM).body(resource);
    }

    private Map<EnumHelper.StorageCategoryEnum, StorageDownloadHandler> initializeStorageDownloadHandlers() {
        Map<EnumHelper.StorageCategoryEnum, StorageDownloadHandler> handlers =
                new EnumMap<>(EnumHelper.StorageCategoryEnum.class);
        handlers.put(EnumHelper.StorageCategoryEnum.CLOUD, this::handleS3Download);
        handlers.put(EnumHelper.StorageCategoryEnum.SFTP, this::handleSftpDownload);
        return handlers;
    }

    @FunctionalInterface
    private interface StorageDownloadHandler {
        ResponseEntity<?> handle(ReportsMetadata metadata, SystemConfiguration systemConfiguration);
    }

    // ─────────────────────────── S3 REPORT PREVIEW ───────────────────────────

    @Override
    public ResponseEntity<?> previewS3Report(CommonRequestObject reqobj) {
        try {
            ReportsMetadata metadata = mapper.convertValue(reqobj.getRequestObject(), ReportsMetadata.class);
            String productName = metadata.getProductName();
            SystemConfiguration systemConfig = helperService.getSystemConfiguration(productName);
            if (systemConfig == null) {
                return helperService.buildNotFoundResponse(ReportsConstants.SYSTEM_CONFIG_NOT_FOUND + productName);
            }
            EnumHelper.ReportFormatEnum format = metadata.getReportFormat();
            if (format == null) {
                return helperService.buildBadRequestResponse(ReportsConstants.ERR_REPORT_FORMAT_MISSING);
            }
            byte[] fileBytes = s3service.downloadAsBytes(metadata.getFilePath(), productName,
                    systemConfig.getFileStorageInfo());

            ByteArrayResource resource = new ByteArrayResource(fileBytes);
            HttpHeaders responseHeaders = new HttpHeaders();
            responseHeaders.setContentType(resolveContentType(format));
            responseHeaders.setContentDispositionFormData(ReportsConstants.ATTACHMENT, metadata.getFileName());
            return new ResponseEntity<>(resource, responseHeaders, HttpStatus.OK);
        } catch (Exception e) {
            log.error(ReportsConstants.ERR_PREVIEW_S3_FAILED + "{}", e.getMessage(), e);
            return helperService.buildInternalErrorResponse(ReportsConstants.ERR_PREVIEW_S3_FAILED + e.getMessage());
        }
    }

    private MediaType resolveContentType(EnumHelper.ReportFormatEnum format) {
        return switch (format) {
            case CSV -> MediaType.parseMediaType(ReportsConstants.CONTENT_TYPE_TEXT_CSV);
            case XLSX -> MediaType.parseMediaType(ReportsConstants.CONTENT_TYPE_XLSX);
            case PDF -> MediaType.APPLICATION_PDF;
        };
    }

    private ResponseEntity<?> buildPdfInlineResponse(byte[] fileBytes, String fileName) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + fileName + "\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(new ByteArrayResource(fileBytes));
    }

    private ResponseEntity<?> buildXlsxPreviewResponse(byte[] fileBytes, String fileName,
                                                        Integer requestedSheetIndex) throws IOException {
        DataFormatter formatter = new DataFormatter();
        ZipSecureFile.setMinInflateRatio(0.001);
        ZipSecureFile.setMaxFileCount(5000);
        try (Workbook workbook = new XSSFWorkbook(new ByteArrayInputStream(fileBytes))) {
            List<Map<String, Object>> sheetInfoList = buildSheetInfoList(workbook);
            int targetIndex = resolveTargetSheetIndex(workbook, sheetInfoList, requestedSheetIndex);
            Sheet sheet = workbook.getSheetAt(targetIndex);
            int headerRowIndex = findHeaderRowIndex(sheet, formatter);
            // colHeaders: actual Excel column index → header label (preserves alignment)
            Map<Integer, String> colHeaders = readHeaderColumnMap(sheet.getRow(headerRowIndex), formatter);
            List<String> headers = new ArrayList<>(colHeaders.values());
            List<List<String>> rows = readDataRows(sheet, headerRowIndex, colHeaders, formatter);
            int totalRows = Math.max(0, sheet.getLastRowNum() - headerRowIndex);
            return buildTablePreviewResponse(fileName, "XLSX", headers, rows, totalRows,
                    sheet.getSheetName(), sheetInfoList);
        }
    }

    private List<Map<String, Object>> buildSheetInfoList(Workbook workbook) {
        List<Map<String, Object>> list = new ArrayList<>();
        for (int i = 0; i < workbook.getNumberOfSheets(); i++) {
            Sheet s = workbook.getSheetAt(i);
            Map<String, Object> info = new LinkedHashMap<>();
            info.put(ReportsConstants.KEY_PREVIEW_SHEET_INDEX, i);
            info.put("sheetName", s.getSheetName());
            info.put("rowCount", Math.max(0, s.getLastRowNum()));
            list.add(info);
        }
        return list;
    }

    private int resolveTargetSheetIndex(Workbook workbook, List<Map<String, Object>> sheetInfoList,
                                         Integer requestedSheetIndex) {
        int sheetCount = workbook.getNumberOfSheets();
        if (requestedSheetIndex != null && requestedSheetIndex >= 0 && requestedSheetIndex < sheetCount) {
            return requestedSheetIndex;
        }
        // auto-select the sheet with the most rows
        int best = 0;
        int maxRows = -1;
        for (Map<String, Object> info : sheetInfoList) {
            int rc = (int) info.get("rowCount");
            int idx = (int) info.get(ReportsConstants.KEY_PREVIEW_SHEET_INDEX);
            if (rc > maxRows) {
                maxRows = rc;
                best = idx;
            }
        }
        return best;
    }

    private int findHeaderRowIndex(Sheet sheet, DataFormatter formatter) {
        int headerRowIndex = 0;
        int maxCellCount = 0;
        for (int i = 0; i <= sheet.getLastRowNum(); i++) {
            Row r = sheet.getRow(i);
            if (r == null) continue;
            int cellCount = 0;
            for (Cell c : r) {
                if (!formatter.formatCellValue(c).isBlank()) cellCount++;
            }
            if (cellCount > maxCellCount) {
                maxCellCount = cellCount;
                headerRowIndex = i;
            }
        }
        return headerRowIndex;
    }

    private Map<Integer, String> readHeaderColumnMap(Row headerRow, DataFormatter formatter) {
        Map<Integer, String> colHeaders = new LinkedHashMap<>();
        if (headerRow == null) return colHeaders;
        for (int i = 0; i < headerRow.getLastCellNum(); i++) {
            Cell cell = headerRow.getCell(i, Row.MissingCellPolicy.CREATE_NULL_AS_BLANK);
            String val = formatter.formatCellValue(cell);
            if (!val.isBlank()) colHeaders.put(i, val);
        }
        return colHeaders;
    }

    private List<List<String>> readDataRows(Sheet sheet, int headerRowIndex,
                                             Map<Integer, String> colHeaders, DataFormatter formatter) {
        List<List<String>> rows = new ArrayList<>();
        List<Integer> colIndices = new ArrayList<>(colHeaders.keySet());
        int lastRowNum = sheet.getLastRowNum();
        for (int i = headerRowIndex + 1; i <= lastRowNum && rows.size() < ReportsConstants.PREVIEW_MAX_ROWS; i++) {
            Row row = sheet.getRow(i);
            if (row == null) continue;
            List<String> rowData = new ArrayList<>();
            for (int colIdx : colIndices) {
                rowData.add(formatter.formatCellValue(row.getCell(colIdx, Row.MissingCellPolicy.CREATE_NULL_AS_BLANK)));
            }
            rows.add(rowData);
        }
        return rows;
    }

    private ResponseEntity<?> buildCsvPreviewResponse(byte[] fileBytes, String fileName) throws IOException {
        List<String> headers = new ArrayList<>();
        List<List<String>> rows = new ArrayList<>();
        int totalRows = 0;

        try (Reader reader = new InputStreamReader(new ByteArrayInputStream(fileBytes), StandardCharsets.UTF_8);
             CSVParser parser = CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true).build().parse(reader)) {

            headers.addAll(parser.getHeaderNames());

            for (CSVRecord csvRow : parser) {
                totalRows++;
                if (rows.size() < ReportsConstants.PREVIEW_MAX_ROWS) {
                    List<String> rowData = new ArrayList<>();
                    for (String header : headers) {
                        rowData.add(csvRow.get(header));
                    }
                    rows.add(rowData);
                }
            }
        }

        return buildTablePreviewResponse(fileName, "CSV", headers, rows, totalRows, null, null);
    }

    private ResponseEntity<?> buildTablePreviewResponse(String fileName, String fileType,
                                                         List<String> headers, List<List<String>> rows,
                                                         int totalRows, String previewSheetName,
                                                         List<Map<String, Object>> sheets) {
        StringBuilder xml = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<response>\n");
        xml.append("  <success>true</success>\n");
        xml.append("  <message>").append(escapeXml(ReportsConstants.MSG_S3_PREVIEW_GENERATED)).append("</message>\n");
        xml.append("  <statusCode>").append(HttpStatus.OK.value()).append("</statusCode>\n");
        xml.append("  <timestamp>").append(Instant.now()).append("</timestamp>\n");
        xml.append("  <responseObject>\n");
        xml.append("    <fileName>").append(escapeXml(fileName)).append("</fileName>\n");
        xml.append("    <fileType>").append(escapeXml(fileType)).append("</fileType>\n");
        if (previewSheetName != null) {
            xml.append("    <previewSheet>").append(escapeXml(previewSheetName)).append("</previewSheet>\n");
        }
        if (sheets != null) {
            xml.append("    <sheets>\n");
            for (Map<String, Object> sheet : sheets) {
                xml.append("      <sheet>\n");
                xml.append("        <sheetIndex>").append(sheet.get(ReportsConstants.KEY_PREVIEW_SHEET_INDEX)).append("</sheetIndex>\n");
                xml.append("        <sheetName>").append(escapeXml((String) sheet.get("sheetName"))).append("</sheetName>\n");
                xml.append("        <rowCount>").append(sheet.get("rowCount")).append("</rowCount>\n");
                xml.append("      </sheet>\n");
            }
            xml.append("    </sheets>\n");
        }
        xml.append("    <totalRows>").append(totalRows).append("</totalRows>\n");
        xml.append("    <rowsShown>").append(rows.size()).append("</rowsShown>\n");
        xml.append("    <headers>\n");
        for (String header : headers) {
            xml.append("      <header>").append(escapeXml(header)).append("</header>\n");
        }
        xml.append("    </headers>\n");
        xml.append("    <rows>\n");
        for (List<String> row : rows) {
            xml.append("      <row>\n");
            for (String cell : row) {
                xml.append("        <cell>").append(escapeXml(cell)).append("</cell>\n");
            }
            xml.append("      </row>\n");
        }
        xml.append("    </rows>\n");
        xml.append("  </responseObject>\n");
        xml.append("</response>");
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_XML)
                .body(xml.toString());
    }

    private String escapeXml(String value) {
        if (value == null) return "";
        return value.replace("&", "&amp;")
                    .replace("<", "&lt;")
                    .replace(">", "&gt;")
                    .replace("\"", "&quot;")
                    .replace("'", "&apos;");
    }
}
