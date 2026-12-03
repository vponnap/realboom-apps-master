package com.railcab.reports.setup.reportsconfig.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.constants.EnumHelper.ReportTypeEnum;
import com.railcab.reports.exceptions.ServiceOperationException;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.setup.reportsconfig.model.ReportSpecHistory;
import com.railcab.reports.setup.reportsconfig.model.ReportsConfiguration;
import com.railcab.reports.setup.reportsconfig.repository.ReportSpecHistoryRepository;
import com.railcab.reports.setup.reportsconfig.repository.ReportsConfigurationRepository;
import com.railcab.reports.testsupport.Populator;

@ExtendWith(MockitoExtension.class)
class ReportConfigurationServiceHelperImplTest {

    @Mock
    private ReportSpecHistoryRepository historyRepository;
    @Mock
    private ReportsConfigurationRepository configRepository;

    private ReportConfigurationServiceHelperImpl helper;

    @BeforeEach
    void setUp() {
        helper = new ReportConfigurationServiceHelperImpl(new ObjectMapper(), historyRepository, configRepository);
    }

    @Test
    void newSpecsGetACodeVersionOneAndZeroedStatistics() {
        ReportSpec spec = new ReportSpec();
        spec.setOutputFileName("Daily Settlement!");
        spec.setTotalRuns(9);
        spec.setSuccessRate(55.0);

        ReportSpec normalized = helper.normalizeNewReportSpec("rides", spec);

        assertThat(normalized.getReportCode()).startsWith("RIDES_DAILY_SETTLEMENT").matches(".*_[A-F0-9]{6}");
        assertThat(normalized.getVersion()).isEqualTo(1);
        assertThat(normalized.getTotalRuns()).isZero();
        assertThat(normalized.getSuccessCount()).isZero();
        assertThat(normalized.getSuccessRate()).isZero();
        assertThat(normalized.getActive()).isTrue();
        assertThat(normalized.getDeprecated()).isFalse();
        assertThat(normalized.getCreatedAt()).isNotNull();
    }

    @Test
    void normalizeKeepsAnExistingCodeAndExplicitFlags() {
        ReportSpec spec = new ReportSpec();
        spec.setReportCode("KEEP");
        spec.setActive(false);
        spec.setDeprecated(true);

        ReportSpec normalized = helper.normalizeNewReportSpec("rides", spec);

        assertThat(normalized.getReportCode()).isEqualTo("KEEP");
        assertThat(normalized.getActive()).isFalse();
        assertThat(normalized.getDeprecated()).isTrue();

        ReportSpec blankCode = new ReportSpec();
        blankCode.setReportCode(" ");
        blankCode.setOutputFileName("x");
        assertThat(helper.normalizeNewReportSpec("p", blankCode).getReportCode()).startsWith("P_X_");
    }

    @Test
    void applyUpdatableFieldsCopiesEveryProvidedFieldForAnUnspecificFormat() {
        ReportSpec source = Populator.populated(ReportSpec.class);
        source.setReportFormat(ReportFormatEnum.CSV);
        ReportSpec target = new ReportSpec();

        helper.applyUpdatableFields(source, target);

        assertThat(target).usingRecursiveComparison()
                .ignoringFields("maxAllowedRowCountForPdf", "maxAllowedRowCountForXLSX", "xlsxRowsPerFileLimit",
                        "xlsxRowsPerSheetLimit", "xlsxOverflowMode", "lastExecutedAt", "totalRuns", "successCount",
                        "successRate", "version", "createdBy", "createdAt", "updatedBy", "updatedAt", "deleted",
                        "deletedAt", "deletedBy", "totalAmount", "executionBatchId", "reportCode")
                .isEqualTo(source);
        assertThat(target.getMaxAllowedRowCountForPdf()).isNull();
        assertThat(target.getMaxAllowedRowCountForXLSX()).isNull();
        assertThat(target.getXlsxRowsPerFileLimit()).isNull();
        assertThat(target.getXlsxOverflowMode()).isNull();
    }

    @Test
    void pdfKeepsOnlyThePdfRowLimitAndXlsxKeepsOnlyTheXlsxLimits() {
        ReportSpec pdf = Populator.populated(ReportSpec.class);
        pdf.setReportFormat(ReportFormatEnum.PDF);
        ReportSpec pdfTarget = new ReportSpec();
        pdfTarget.setMaxAllowedRowCountForXLSX(5L);
        helper.applyUpdatableFields(pdf, pdfTarget);
        assertThat(pdfTarget.getMaxAllowedRowCountForPdf()).isEqualTo(pdf.getMaxAllowedRowCountForPdf());
        assertThat(pdfTarget.getMaxAllowedRowCountForXLSX()).isNull();
        assertThat(pdfTarget.getXlsxRowsPerSheetLimit()).isNull();

        ReportSpec xlsx = Populator.populated(ReportSpec.class);
        xlsx.setReportFormat(ReportFormatEnum.XLSX);
        ReportSpec xlsxTarget = new ReportSpec();
        helper.applyUpdatableFields(xlsx, xlsxTarget);
        assertThat(xlsxTarget.getMaxAllowedRowCountForPdf()).isNull();
        assertThat(xlsxTarget.getMaxAllowedRowCountForXLSX()).isEqualTo(xlsx.getMaxAllowedRowCountForXLSX());
        assertThat(xlsxTarget.getXlsxRowsPerFileLimit()).isEqualTo(xlsx.getXlsxRowsPerFileLimit());
        assertThat(xlsxTarget.getXlsxOverflowMode()).isEqualTo(xlsx.getXlsxOverflowMode());
    }

    @Test
    void changingTheFormatDropsTheOldCustomizedHeadersUnlessNewOnesAreSent() {
        ReportSpec source = new ReportSpec();
        source.setReportFormat(ReportFormatEnum.PDF);
        ReportSpec target = new ReportSpec();
        target.setReportFormat(ReportFormatEnum.CSV);
        target.setCustomizedHeaderColumns(Map.of("a", "A"));

        helper.applyUpdatableFields(source, target);
        assertThat(target.getCustomizedHeaderColumns()).isNull();
        assertThat(target.getReportFormat()).isEqualTo(ReportFormatEnum.PDF);

        source.setCustomizedHeaderColumns(Map.of("b", "B"));
        target.setReportFormat(ReportFormatEnum.CSV);
        helper.applyUpdatableFields(source, target);
        assertThat(target.getCustomizedHeaderColumns()).containsEntry("b", "B");
    }

    @Test
    void applyUpdatableFieldsLeavesUntouchedWhatTheSourceDoesNotProvide() {
        ReportSpec target = new ReportSpec();
        target.setSourceCollection("keep");
        target.setReportType(ReportTypeEnum.SUMMARY);
        target.setOutputFileName("name");
        target.setHtmlTemplateCode("html");
        ReportSpec source = new ReportSpec();
        source.setOutputFileName(" ");
        source.setHtmlTemplateCode(" ");

        helper.applyUpdatableFields(source, target);

        assertThat(target.getSourceCollection()).isEqualTo("keep");
        assertThat(target.getReportType()).isEqualTo(ReportTypeEnum.SUMMARY);
        assertThat(target.getOutputFileName()).isEqualTo("name");
        assertThat(target.getHtmlTemplateCode()).isNull();
    }

    @Test
    void deepCopyProducesAnIndependentCopyAndWrapsFailures() throws Exception {
        ReportSpec spec = new ReportSpec();
        spec.setReportCode("RC");
        spec.setEmailRecipients(new java.util.ArrayList<>(List.of("a@example.com")));

        ReportSpec copy = helper.deepCopy(spec);
        copy.getEmailRecipients().add("b@example.com");

        assertThat(copy.getReportCode()).isEqualTo("RC");
        assertThat(spec.getEmailRecipients()).containsExactly("a@example.com");

        ObjectMapper broken = mock(ObjectMapper.class);
        when(broken.writeValueAsString(any())).thenThrow(new JsonProcessingException("bad") {
        });
        ReportConfigurationServiceHelperImpl failing = new ReportConfigurationServiceHelperImpl(broken, historyRepository,
                configRepository);
        assertThatThrownBy(() -> failing.deepCopy(spec)).isInstanceOf(ServiceOperationException.class);
    }

    @Test
    void historySnapshotsAreSavedWithTheirReason() {
        ReportSpec spec = new ReportSpec();
        spec.setReportCode("RC");
        spec.setVersion(4);

        helper.saveReportHistory("RIDES", spec, "semantic update");

        ArgumentCaptor<ReportSpecHistory> saved = ArgumentCaptor.forClass(ReportSpecHistory.class);
        verify(historyRepository).save(saved.capture());
        assertThat(saved.getValue().getProductName()).isEqualTo("RIDES");
        assertThat(saved.getValue().getReportCode()).isEqualTo("RC");
        assertThat(saved.getValue().getVersion()).isEqualTo(4);
        assertThat(saved.getValue().getChangeReason()).isEqualTo("semantic update");
        assertThat(saved.getValue().getSnapshotJson()).contains("\"reportCode\":\"RC\"");
    }

    @Test
    void historySaveFailuresAreTranslated() throws Exception {
        ReportSpec spec = new ReportSpec();
        doThrow(new DataAccessResourceFailureException("db")).when(historyRepository).save(any());
        assertThatThrownBy(() -> helper.saveReportHistory("P", spec, "r"))
                .isInstanceOf(DataAccessResourceFailureException.class);

        doThrow(new IllegalStateException("x")).when(historyRepository).save(any());
        assertThatThrownBy(() -> helper.saveReportHistory("P", spec, "r")).isInstanceOf(ServiceOperationException.class);

        ObjectMapper broken = mock(ObjectMapper.class);
        when(broken.writeValueAsString(any())).thenThrow(new JsonProcessingException("bad") {
        });
        ReportConfigurationServiceHelperImpl failing = new ReportConfigurationServiceHelperImpl(broken, historyRepository,
                configRepository);
        assertThatThrownBy(() -> failing.saveReportHistory("P", spec, "r")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void semanticChangeLooksOnlyAtDefinitionFields() {
        ReportSpec a = Populator.populated(ReportSpec.class);
        ReportSpec same = Populator.populated(ReportSpec.class);
        same.setEmailSubject("different subject");
        same.setVersion(99);
        assertThat(ReportConfigurationServiceHelperImpl.isReportSemanticChange(a, same)).isFalse();

        for (java.util.function.Consumer<ReportSpec> change : List.<java.util.function.Consumer<ReportSpec>>of(
                s -> s.setSourceCollection("other"), s -> s.setSourceCollections(List.of("x")),
                s -> s.setCustomizedHeaderColumns(Map.of("z", "z")), s -> s.setReportType(ReportTypeEnum.SUMMARY),
                s -> s.setTemplateCode("other"), s -> s.setHtmlTemplateCode("other"), s -> s.setEtlEnabled(false),
                s -> s.setTriggerReportOnEtlCompletion(false), s -> s.setEtlJobName("other"),
                s -> s.setHeaderColumns(List.of("z")), s -> s.setSensitiveColumns(List.of("z")))) {
            ReportSpec changed = Populator.populated(ReportSpec.class);
            change.accept(changed);
            assertThat(ReportConfigurationServiceHelperImpl.isReportSemanticChange(a, changed)).isTrue();
        }
    }

    @Test
    void lookupsDelegateToTheRepositories() {
        ReportSpecHistory history = new ReportSpecHistory();
        when(historyRepository.findByReportCodeAndVersion("RC", 2)).thenReturn(Optional.of(history));
        when(historyRepository.findByReportCodeAndVersion("RC", 3)).thenReturn(Optional.empty());
        assertThat(helper.findHistory("RC", 2)).isSameAs(history);
        assertThat(helper.findHistory("RC", 3)).isNull();

        ReportsConfiguration config = new ReportsConfiguration();
        when(configRepository.findByReportCode("RC")).thenReturn(Optional.of(config));
        when(configRepository.findByReportCode("NONE")).thenReturn(Optional.empty());
        assertThat(helper.findConfigByReportCode("RC")).isSameAs(config);
        assertThat(helper.findConfigByReportCode("NONE")).isNull();

        when(configRepository.findByProductName("RIDES")).thenReturn(Optional.of(config));
        when(configRepository.findByProductName("NONE")).thenReturn(Optional.empty());
        assertThat(helper.findByProduct("RIDES")).isSameAs(config);
        assertThatThrownBy(() -> helper.findByProduct("NONE")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void copyNonNullPropertiesLeavesTargetValuesWhereTheSourceIsNull() {
        ReportSpec source = new ReportSpec();
        source.setSourceCollection("new");
        ReportSpec target = new ReportSpec();
        target.setSourceCollection("old");
        target.setOutputFileName("kept");

        helper.copyNonNullProperties(source, target);

        assertThat(target.getSourceCollection()).isEqualTo("new");
        assertThat(target.getOutputFileName()).isEqualTo("kept");
    }
}
