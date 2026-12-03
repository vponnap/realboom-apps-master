package com.railcab.reports.generation.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.setup.reportsconfig.repository.ReportSpecHistoryRepository;
import com.railcab.reports.setup.reportsconfig.repository.ReportsConfigurationRepository;
import com.railcab.reports.setup.systemconfig.repository.SystemConfigurationRepository;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.setup.reportsconfig.model.ReportSpecHistory;
import com.railcab.reports.setup.reportsconfig.model.ReportsConfiguration;

class ReportConfigServiceImplTest {

	private final ReportsConfigurationRepository reportsConfigurationRepository = mock(ReportsConfigurationRepository.class);
	private final SystemConfigurationRepository systemConfigurationRepository = mock(SystemConfigurationRepository.class);
	private final ReportSpecHistoryRepository reportSpecHistoryRepository = mock(ReportSpecHistoryRepository.class);
	private final ReportConfigServiceImpl service =
			new ReportConfigServiceImpl(reportsConfigurationRepository, systemConfigurationRepository,
					reportSpecHistoryRepository);

	@Test
	void loadSpecShouldQueryActiveConfigByProductAndReportCode() {
		ReportSpec spec = reportSpec("ACQDEV_CB217278", 1);
		ReportsConfiguration config = new ReportsConfiguration();
		config.setProductName("ACQDEV");
		config.setReportSpecifications(List.of(spec));
		when(reportsConfigurationRepository.findByProductNameAndReportCode("ACQDEV", "ACQDEV_CB217278"))
				.thenReturn(Optional.of(config));

		ReportSpec result = service.loadSpec("ACQDEV_CB217278", 1, "ACQDEV");

		assertEquals(spec, result);
		verify(reportsConfigurationRepository).findByProductNameAndReportCode("ACQDEV", "ACQDEV_CB217278");
	}

	@Test
	void loadSpecShouldTreatMissingActiveSpecVersionAsDefaultVersion() {
		ReportSpec spec = reportSpec("TESTFORJOB_F18084FC", null);
		ReportsConfiguration config = new ReportsConfiguration();
		config.setProductName("TESTFORJOB");
		config.setReportSpecifications(List.of(spec));
		when(reportsConfigurationRepository.findByProductNameAndReportCode("TESTFORJOB", "TESTFORJOB_F18084FC"))
				.thenReturn(Optional.of(config));

		ReportSpec result = service.loadSpec("TESTFORJOB_F18084FC", ReportsConstants.DEFAULT_VERSION, "TESTFORJOB");

		assertEquals("TESTFORJOB_F18084FC", result.getReportCode());
		assertEquals(ReportsConstants.DEFAULT_VERSION, result.getVersion());
	}

	@Test
	void loadSpecHistoryFallbackShouldIncludeProductName() throws Exception {
		ReportSpec restored = reportSpec("ACQDEV_CB217278", 1);
		ReportsConfiguration config = new ReportsConfiguration();
		config.setProductName("ACQDEV");
		config.setReportSpecifications(List.of(reportSpec("OTHER_REPORT", 1)));
		when(reportsConfigurationRepository.findByProductNameAndReportCode("ACQDEV", "ACQDEV_CB217278"))
				.thenReturn(Optional.of(config));

		ReportSpecHistory history = new ReportSpecHistory();
		history.setProductName("ACQDEV");
		history.setReportCode("ACQDEV_CB217278");
		history.setVersion(1);
		history.setSnapshotJson(new ObjectMapper().writeValueAsString(restored));
		when(reportSpecHistoryRepository.findByReportCodeAndProductNameAndVersion("ACQDEV_CB217278", "ACQDEV", 1))
				.thenReturn(Optional.of(history));

		ReportSpec result = service.loadSpec("ACQDEV_CB217278", 1, "ACQDEV");

		assertEquals(restored.getReportCode(), result.getReportCode());
		assertEquals(restored.getVersion(), result.getVersion());
		verify(reportSpecHistoryRepository).findByReportCodeAndProductNameAndVersion("ACQDEV_CB217278", "ACQDEV", 1);
	}

	private ReportSpec reportSpec(String reportCode, Integer version) {
		ReportSpec spec = new ReportSpec();
		spec.setReportCode(reportCode);
		spec.setVersion(version);
		spec.setOutputFileName("Merchant Profile Summary Report");
		return spec;
	}
}
