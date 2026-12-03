package com.railcab.reports.generation.download;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.constants.EnumHelper.StorageCategoryEnum;
import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.generation.metadata.model.ReportsMetadata;
import com.railcab.reports.generation.orchestration.ReportGenerationOrchestratorHelperImpl;
import com.railcab.reports.generation.storage.file.model.FileStorageInfo;
import com.railcab.reports.generation.storage.s3.S3Service;
import com.railcab.reports.generation.storage.sftp.SFTPService;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;

class ReportDownloadServiceTest {

    private ReportGenerationOrchestratorHelperImpl helper;
    private S3Service s3;
    private SFTPService sftp;
    private ReportDownloadService service;
    private SystemConfiguration systemConfig;
    private FileStorageInfo storage;

    @BeforeEach
    void setUp() {
        helper = mock(ReportGenerationOrchestratorHelperImpl.class);
        s3 = mock(S3Service.class);
        sftp = mock(SFTPService.class);
        service = new ReportDownloadService(new ObjectMapper().findAndRegisterModules(), helper, s3, sftp);
        systemConfig = new SystemConfiguration();
        storage = new FileStorageInfo();
        when(helper.getSystemConfiguration("RIDES")).thenReturn(systemConfig);
        when(helper.buildNotFoundResponse(anyString()))
                .thenAnswer(i -> ResponseEntity.status(404).body(i.getArgument(0)));
        when(helper.buildBadRequestResponse(anyString()))
                .thenAnswer(i -> ResponseEntity.status(400).body(i.getArgument(0)));
        when(helper.buildInternalErrorResponse(anyString()))
                .thenAnswer(i -> ResponseEntity.status(500).body(i.getArgument(0)));
    }

    private static CommonRequestObject request(ReportsMetadata m) {
        return CommonRequestObject.buildRequest(true, null, m);
    }

    private static ReportsMetadata metadata(StorageCategoryEnum channel) {
        ReportsMetadata m = new ReportsMetadata();
        m.setProductName("RIDES");
        m.setFileStorageChannel(channel);
        m.setFileName("r.csv");
        m.setFilePath("/path/r.csv");
        return m;
    }

    @Test
    void downloadReportsMissingConfigurationAsClientErrors() {
        when(helper.getSystemConfiguration("NONE")).thenReturn(null);
        ReportsMetadata unknown = metadata(StorageCategoryEnum.CLOUD);
        unknown.setProductName("NONE");

        assertThat(service.downloadReport(request(unknown)).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(service.downloadReport(request(metadata(null))).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(service.downloadReport(request(metadata(StorageCategoryEnum.CLOUD))).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void cloudDownloadsReturnAPresignedUrl() {
        storage.setProvider(StorageCategoryEnum.CLOUD);
        when(helper.getStorageConfiguration(systemConfig, StorageCategoryEnum.CLOUD)).thenReturn(storage);
        when(helper.extractS3ObjectKey("/path/r.csv")).thenReturn("key");
        when(s3.generatePresignedUrl(eq("RIDES"), eq("key"), any())).thenReturn("https://signed");

        ResponseEntity<?> response = service.downloadReport(request(metadata(StorageCategoryEnum.CLOUD)));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(String.valueOf(response.getBody())).contains("https://signed");
    }

    @Test
    void sftpDownloadsStreamTheFileAsAnAttachment() {
        storage.setProvider(StorageCategoryEnum.SFTP);
        when(helper.getStorageConfiguration(systemConfig, StorageCategoryEnum.SFTP)).thenReturn(storage);
        when(sftp.downloadFileFromSftp(eq("/path/r.csv"), eq("RIDES"), any()))
                .thenReturn(new ByteArrayResource("data".getBytes()));

        ResponseEntity<?> response = service.downloadReport(request(metadata(StorageCategoryEnum.SFTP)));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_OCTET_STREAM);
        assertThat(response.getHeaders().getFirst("Content-Disposition")).contains("r.csv");
    }

    @Test
    void unsupportedProvidersAndFailuresAreReported() {
        storage.setProvider(StorageCategoryEnum.MOUNT);
        when(helper.getStorageConfiguration(systemConfig, StorageCategoryEnum.MOUNT)).thenReturn(storage);

        assertThat(service.downloadReport(request(metadata(StorageCategoryEnum.MOUNT))).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(service.downloadReport(null).getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
    }

    @Test
    void s3PreviewReturnsTheFileWithItsContentType() throws Exception {
        when(s3.downloadAsBytes(eq("/path/r.csv"), eq("RIDES"), any())).thenReturn("a,b".getBytes());
        ReportsMetadata csv = metadata(StorageCategoryEnum.CLOUD);
        csv.setReportFormat(ReportFormatEnum.CSV);
        ReportsMetadata xlsx = metadata(StorageCategoryEnum.CLOUD);
        xlsx.setReportFormat(ReportFormatEnum.XLSX);
        ReportsMetadata pdf = metadata(StorageCategoryEnum.CLOUD);
        pdf.setReportFormat(ReportFormatEnum.PDF);

        assertThat(service.previewS3Report(request(csv)).getHeaders().getContentType().toString()).contains("csv");
        assertThat(service.previewS3Report(request(xlsx)).getHeaders().getContentType().toString())
                .contains("spreadsheet");
        ResponseEntity<?> pdfResponse = service.previewS3Report(request(pdf));
        assertThat(pdfResponse.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PDF);
        assertThat(pdfResponse.getBody()).isInstanceOf(ByteArrayResource.class);
    }

    @Test
    void s3PreviewValidatesTheRequestAndReportsFailures() throws Exception {
        ReportsMetadata noFormat = metadata(StorageCategoryEnum.CLOUD);
        ReportsMetadata unknown = metadata(StorageCategoryEnum.CLOUD);
        unknown.setProductName("NONE");
        unknown.setReportFormat(ReportFormatEnum.CSV);
        when(helper.getSystemConfiguration("NONE")).thenReturn(null);

        assertThat(service.previewS3Report(request(noFormat)).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(service.previewS3Report(request(unknown)).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);

        noFormat.setReportFormat(ReportFormatEnum.CSV);
        when(s3.downloadAsBytes(anyString(), anyString(), anyList())).thenThrow(new java.io.IOException("s3"));
        assertThat(service.previewS3Report(request(noFormat)).getStatusCode())
                .isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
    }

    @Test
    void csvPreviewListsHeadersRowsAndEscapesXml() {
        byte[] csv = "name,note\nbob,\"<b>&\"\nann,x\n".getBytes(StandardCharsets.UTF_8);

        ResponseEntity<?> response = ReflectionTestUtils.invokeMethod(service, "buildCsvPreviewResponse", csv, "f.csv");

        String xml = String.valueOf(response.getBody());
        assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_XML);
        assertThat(xml).contains("<header>name</header>", "<totalRows>2</totalRows>", "&lt;b&gt;&amp;");
    }

    @Test
    void xlsxPreviewPicksTheBiggestSheetAndItsWidestRowAsHeader() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (XSSFWorkbook wb = new XSSFWorkbook()) {
            XSSFSheet small = wb.createSheet("small");
            small.createRow(0).createCell(0).setCellValue("only");
            XSSFSheet big = wb.createSheet("big");
            big.createRow(0).createCell(0).setCellValue("title");
            var header = big.createRow(1);
            header.createCell(0).setCellValue("id");
            header.createCell(1).setCellValue("name");
            for (int i = 2; i < 5; i++) {
                var row = big.createRow(i);
                row.createCell(0).setCellValue(i);
                row.createCell(1).setCellValue("n" + i);
            }
            big.createRow(6);
            wb.write(out);
        }

        ResponseEntity<?> auto = ReflectionTestUtils.invokeMethod(service, "buildXlsxPreviewResponse", out.toByteArray(),
                "f.xlsx", null);
        ResponseEntity<?> explicit = ReflectionTestUtils.invokeMethod(service, "buildXlsxPreviewResponse",
                out.toByteArray(), "f.xlsx", 0);

        String autoXml = String.valueOf(auto.getBody());
        assertThat(autoXml).contains("<previewSheet>big</previewSheet>", "<header>id</header>", "<header>name</header>",
                "<rowsShown>");
        assertThat(String.valueOf(explicit.getBody())).contains("<previewSheet>small</previewSheet>");
    }

    @Test
    void pdfInlineResponsesCarryTheFileName() {
        ResponseEntity<?> response = ReflectionTestUtils.invokeMethod(service, "buildPdfInlineResponse", new byte[] { 1 },
                "r.pdf");

        assertThat(response.getHeaders().getFirst("Content-Disposition")).isEqualTo("inline; filename=\"r.pdf\"");
        assertThat(List.of(response.getHeaders().getContentType())).containsExactly(MediaType.APPLICATION_PDF);
    }
}
