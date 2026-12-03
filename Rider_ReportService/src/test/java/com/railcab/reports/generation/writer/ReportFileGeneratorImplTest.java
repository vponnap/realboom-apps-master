package com.railcab.reports.generation.writer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.function.Consumer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.railcab.reports.constants.EnumHelper.CloudVendorEnum;
import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.constants.EnumHelper.StorageCategoryEnum;
import com.railcab.reports.generation.dto.InMemoryReportResult;
import com.railcab.reports.generation.dto.ReportExecutionResult;
import com.railcab.reports.generation.metadata.ReportMetadataService;
import com.railcab.reports.generation.metadata.model.ReportsMetadata;
import com.railcab.reports.generation.metadata.repository.ReportsMetadataRepository;
import com.railcab.reports.generation.reportformats.ReportFormatWriterStrategy;
import com.railcab.reports.generation.storage.file.model.FileStorageInfo;
import com.railcab.reports.generation.storage.s3.S3Service;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.util.report.ReportEtaEstimator;
import com.railcab.reports.util.report.ReportIteratorBuilder;
import com.railcab.reports.util.report.UnifiedDataIterator;

class ReportFileGeneratorImplTest {

    private S3Service s3;
    private ReportsMetadataRepository metadataRepository;
    private ReportIteratorBuilder iteratorBuilder;
    private ReportEtaEstimator eta;
    private ReportMetadataService metadataService;
    private ReportFormatWriterStrategy csvWriter;
    private ReportFormatWriterStrategy xlsxWriter;
    private ReportFileGeneratorImpl generator;

    private SystemConfiguration system;
    private ReportSpec spec;
    private ReportsMetadata metadata;
    private UnifiedDataIterator data;
    private List<String> written;

    @BeforeEach
    void setUp() {
        s3 = mock(S3Service.class);
        metadataRepository = mock(ReportsMetadataRepository.class);
        iteratorBuilder = mock(ReportIteratorBuilder.class);
        eta = mock(ReportEtaEstimator.class);
        metadataService = mock(ReportMetadataService.class);
        csvWriter = mock(ReportFormatWriterStrategy.class);
        xlsxWriter = mock(ReportFormatWriterStrategy.class);
        when(csvWriter.format()).thenReturn(ReportFormatEnum.CSV);
        when(xlsxWriter.format()).thenReturn(ReportFormatEnum.XLSX);
        generator = new ReportFileGeneratorImpl(s3, metadataRepository, iteratorBuilder, eta, metadataService,
                List.of(csvWriter, xlsxWriter));

        FileStorageInfo storage = new FileStorageInfo();
        storage.setProvider(StorageCategoryEnum.CLOUD);
        storage.setCloudVendorProvider(CloudVendorEnum.AWS_S3);
        storage.setBucketPath("reports");
        system = new SystemConfiguration();
        system.setAesKey("aes");
        system.setFileStorageInfo(List.of(storage));
        spec = new ReportSpec();
        spec.setReportFormat(ReportFormatEnum.CSV);
        spec.setAmountFieldName("amount");
        spec.setDateFieldName("created");
        metadata = new ReportsMetadata();
        data = mock(UnifiedDataIterator.class);
        written = new ArrayList<>();
    }

    private static Map<String, Object> row(Object amount, Object created) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("amount", amount);
        row.put("created", created);
        return row;
    }

    @SafeVarargs
    private void rows(Map<String, Object>... rows) {
        when(iteratorBuilder.buildUnifiedIterator(data)).thenReturn(List.of(rows).iterator());
    }

    /** Makes the writer drain the iterator, as the real writers do, and the upload run the writer. */
    private void writersDrainTheIterator() {
        org.mockito.Mockito.doAnswer(i -> {
            Iterator<Map<String, Object>> it = i.getArgument(0);
            while (it.hasNext()) {
                written.add(String.valueOf(it.next().get("amount")));
            }
            return null;
        }).when(csvWriter).write(any(), any(OutputStream.class), any(), any(), anyString());
        org.mockito.Mockito.doAnswer(i -> {
            Consumer<OutputStream> writer = i.getArgument(3);
            writer.accept(new java.io.ByteArrayOutputStream());
            return "https://s3/url";
        }).when(s3).uploadStreamingToS3Multipart(anyString(), any(), anyString(), any());
    }

    @Test
    void generationStreamsRowsTotalsAmountsAndTracksTheDataDateRange() throws Exception {
        writersDrainTheIterator();
        rows(row(10, LocalDate.of(2026, 1, 1)), row("1,234.50 INR", LocalDateTime.of(2026, 1, 2, 3, 4)),
                row("garbage", Instant.parse("2026-01-03T10:00:00Z")), row(null, "2026-01-04T10:00:00"),
                row(2.5, OffsetDateTime.of(2026, 1, 5, 1, 0, 0, 0, ZoneOffset.UTC)),
                row(1, ZonedDateTime.of(2026, 1, 6, 1, 0, 0, 0, ZoneOffset.UTC)), row(1, "a b/c"), row(1, null));

        ReportExecutionResult result = generator.generateReportSync(data, system, spec, "daily.csv", metadata, "RIDES");

        assertThat(result.getFilePath()).isEqualTo("https://s3/url");
        assertThat(result.getTotalRecords()).isEqualTo(8);
        assertThat(result.getTotalAmount()).isEqualTo(10 + 1234.50 + 0 + 2.5 + 1 + 1 + 1);
        assertThat(result.getChunkDataStartDate()).isEqualTo("2026-01-01");
        assertThat(result.getChunkDataEndDate()).isEqualTo("a_b_c");
        assertThat(metadata.getRecordsProcessed()).isEqualTo(8);
        ArgumentCaptor<String> key = ArgumentCaptor.forClass(String.class);
        verify(s3).uploadStreamingToS3Multipart(eq("RIDES"), any(FileStorageInfo.class), key.capture(), any());
        assertThat(key.getValue()).isEqualTo("reports/daily.csv");
        verify(data).close();
        verify(metadataService, org.mockito.Mockito.atLeastOnce()).checkCancellation(metadata);
    }

    @Test
    void chunkGenerationStopsAtTheRowLimitAndCanKeepTheDataSourceOpen() throws Exception {
        writersDrainTheIterator();
        rows(row(1, "2026-02-01"), row(1, "2026-02-02"), row(1, "2026-02-03"));

        ReportExecutionResult result = generator.generateReportChunkSync(data, system, spec, "chunk.csv", metadata,
                "RIDES", 2, false);

        assertThat(result.getTotalRecords()).isEqualTo(2);
        assertThat(written).hasSize(2);
        verify(data, never()).close();
    }

    @Test
    void aSlowRunUpdatesTheEtaAndTheStoredMetadata() throws Exception {
        writersDrainTheIterator();
        List<Map<String, Object>> many = new ArrayList<>();
        for (int i = 0; i < 10_000; i++) {
            many.add(row(1, "2026-02-01"));
        }
        when(iteratorBuilder.buildUnifiedIterator(data)).thenReturn(many.iterator());

        generator.generateReportSync(data, system, spec, "big.csv", metadata, "RIDES");

        verify(eta, org.mockito.Mockito.atLeastOnce()).updateEta(metadata);
        verify(metadataRepository, org.mockito.Mockito.atLeastOnce()).update(metadata);
        assertThat(metadata.getAvgTps()).isNotNull();
    }

    @Test
    void cancellationAbortsTheIteration() {
        writersDrainTheIterator();
        rows(row(1, "2026-02-01"));
        doThrow(new CancellationException("cancelled")).when(metadataService).checkCancellation(metadata);

        assertThatThrownBy(() -> generator.generateReportSync(data, system, spec, "x.csv", metadata, "RIDES"))
                .isInstanceOf(CancellationException.class);
        verify(data).close();
    }

    @Test
    void anUnsupportedFormatOrMissingStorageFailsAndStillClosesTheSource() {
        spec.setReportFormat(ReportFormatEnum.PDF);
        writersDrainTheIterator();
        rows(row(1, "2026-02-01"));

        assertThatThrownBy(() -> generator.generateReportSync(data, system, spec, "x.pdf", metadata, "RIDES"))
                .isInstanceOf(IllegalArgumentException.class);
        verify(data).close();

        system.setFileStorageInfo(List.of());
        assertThatThrownBy(() -> generator.generateReportSync(data, system, spec, "x.pdf", metadata, "RIDES"))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void xlsxSpecsGetTheirSheetLimitResolvedAndEncryptionIsOptional() throws Exception {
        spec.setReportFormat(ReportFormatEnum.XLSX);
        system.setAesKey(" ");
        org.mockito.Mockito.doAnswer(i -> {
            Consumer<OutputStream> writer = i.getArgument(3);
            writer.accept(new java.io.ByteArrayOutputStream());
            return "url";
        }).when(s3).uploadStreamingToS3Multipart(anyString(), any(), anyString(), any());
        rows(row(1, "2026-02-01"));

        generator.generateReportSync(data, system, spec, "x.xlsx", metadata, "RIDES");

        assertThat(spec.getXlsxRowsPerSheetLimit()).isNotNull();
        verify(xlsxWriter).write(any(), any(OutputStream.class), eq(spec), eq(" "), eq("x.xlsx"));
    }

    @Test
    void multiCollectionSourcesUseTheirOwnIterator() throws Exception {
        writersDrainTheIterator();
        when(data.isMulti()).thenReturn(true);
        when(data.getMultiCursors()).thenReturn(Map.of());

        ReportExecutionResult result = generator.generateReportSync(data, system, spec, "m.csv", metadata, "RIDES");

        assertThat(result.getTotalRecords()).isZero();
        verify(iteratorBuilder, never()).buildUnifiedIterator(any());
    }

    @Test
    void previewsAreBuiltInMemoryAndCappedAtThePreviewLimit() throws Exception {
        org.mockito.Mockito.doAnswer(i -> {
            Iterator<Map<String, Object>> it = i.getArgument(0);
            OutputStream out = i.getArgument(1);
            while (it.hasNext()) {
                out.write((it.next().get("amount") + "\n").getBytes(StandardCharsets.UTF_8));
            }
            return null;
        }).when(csvWriter).write(any(), any(OutputStream.class), any(), any(), anyString());
        List<Map<String, Object>> many = new ArrayList<>();
        for (int i = 0; i < 5000; i++) {
            many.add(row(i, "2026-02-01"));
        }
        when(iteratorBuilder.buildUnifiedIterator(data)).thenReturn(many.iterator());

        InMemoryReportResult preview = generator.generatePreviewReportInMemory(data, system, spec, "p.csv", metadata);

        assertThat(preview.getFilename()).isEqualTo("p.csv");
        assertThat(preview.getFormat()).isEqualTo(ReportFormatEnum.CSV);
        assertThat(preview.getRecordCount()).isLessThan(5000).isPositive();
        assertThat(preview.getFileBytes()).isNotEmpty();
        verify(data).close();
        verify(csvWriter).write(any(), any(OutputStream.class), eq(spec), eq("aes"), eq("p.csv"));
    }

    @Test
    void previewsWithoutAKeyAreUnencryptedAndFailuresPropagate() throws Exception {
        system.setAesKey(null);
        spec.setReportFormat(ReportFormatEnum.XLSX);
        when(data.isMulti()).thenReturn(true);
        when(data.getMultiCursors()).thenReturn(Map.of());

        InMemoryReportResult preview = generator.generatePreviewReportInMemory(data, system, spec, "p.xlsx", metadata);
        assertThat(preview.getRecordCount()).isZero();
        verify(xlsxWriter).write(any(), any(OutputStream.class), eq(spec), eq(null), eq("p.xlsx"));

        spec.setReportFormat(ReportFormatEnum.PDF);
        assertThatThrownBy(() -> generator.generatePreviewReportInMemory(data, system, spec, "p.pdf", metadata))
                .isInstanceOf(IllegalArgumentException.class);
        verify(data, times(2)).close();
    }
}
