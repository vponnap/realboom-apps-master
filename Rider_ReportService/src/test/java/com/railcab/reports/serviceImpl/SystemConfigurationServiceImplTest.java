package com.railcab.reports.serviceImpl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.reports.setup.customfield.repository.CustomFieldConfigHistoryRepository;
import com.railcab.reports.setup.customfield.repository.CustomFieldConfigRepository;
import com.railcab.reports.setup.reportsconfig.repository.ReportsConfigurationRepository;
import com.railcab.reports.setup.systemconfig.repository.SystemConfigurationRepository;
import com.railcab.reports.setup.systemconfig.model.SystemConfigHistory;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.archival.service.ArchivalCorrectionService;
import com.railcab.reports.archival.service.ArchivalLookupService;
import com.railcab.reports.archival.service.ArchivalRetrievalService;
import com.railcab.reports.generation.storage.file.FileStorageService;
import com.railcab.reports.execution.ReportRedisService;
import com.railcab.reports.generation.storage.s3.S3Service;
import com.railcab.reports.setup.customfield.service.CustomFieldConfigServiceHelperImpl;
import com.railcab.reports.setup.systemconfig.service.SystemConfigurationHelperServiceImpl;
import com.railcab.reports.setup.systemconfig.service.SystemConfigurationHistoryHelper;
import com.railcab.reports.setup.systemconfig.service.SystemConfigurationServiceImpl;
import com.railcab.reports.util.security.AESUtil;

class SystemConfigurationServiceImplTest {

	@Test
	void rollbackSystemConfigShouldRestoreSnapshotAndIncrementVersion() throws Exception {
		SystemConfigurationRepository systemConfigurationRepository = mock(SystemConfigurationRepository.class);
		SystemConfigurationHistoryHelper historyHelper = mock(SystemConfigurationHistoryHelper.class);
		ObjectMapper objectMapper = new ObjectMapper();
		ReportsConfigurationRepository reportsConfigurationRepository = mock(ReportsConfigurationRepository.class);
		SystemConfigurationHelperServiceImpl helperService = mock(SystemConfigurationHelperServiceImpl.class);
		CustomFieldConfigRepository customFieldConfigRepository = mock(CustomFieldConfigRepository.class);
		FileStorageService fileStorageService = mock(FileStorageService.class);
		CustomFieldConfigServiceHelperImpl customFieldHelper = mock(CustomFieldConfigServiceHelperImpl.class);
		CustomFieldConfigHistoryRepository customFieldConfigHistoryRepository = mock(CustomFieldConfigHistoryRepository.class);
		AESUtil aesUtil = mock(AESUtil.class);
		S3Service s3Service = mock(S3Service.class);
		ReportRedisService redisService = mock(ReportRedisService.class);
		ArchivalLookupService archivalLookupService = mock(ArchivalLookupService.class);
		ArchivalRetrievalService archivalRetrievalService = mock(ArchivalRetrievalService.class);
		ArchivalCorrectionService archivalCorrectionService = mock(ArchivalCorrectionService.class);

		SystemConfigurationServiceImpl service = new SystemConfigurationServiceImpl(systemConfigurationRepository,
				historyHelper, objectMapper, reportsConfigurationRepository, helperService, customFieldConfigRepository,
				fileStorageService, customFieldHelper, customFieldConfigHistoryRepository, aesUtil, s3Service,
				redisService, archivalLookupService, archivalRetrievalService, archivalCorrectionService);

		SystemConfiguration snapshotConfig = new SystemConfiguration();
		snapshotConfig.setProductName("PRODUCT_1");
		snapshotConfig.setVersion(2);
		snapshotConfig.setUpdatedAt(Instant.now());

		SystemConfigHistory history = new SystemConfigHistory();
		history.setProductName("PRODUCT_1");
		history.setVersion(2);
		history.setSnapshotJson(objectMapper.writeValueAsString(snapshotConfig));
		when(historyHelper.findHistory("PRODUCT_1", 2)).thenReturn(history);

		SystemConfiguration current = new SystemConfiguration();
		current.setId("sys-001");
		current.setProductName("PRODUCT_1");
		current.setVersion(5);
		current.setIsDeleted(false);
		when(systemConfigurationRepository.findByProductNameNotDeleted("PRODUCT_1")).thenReturn(Optional.of(current));
		when(systemConfigurationRepository.update(any(SystemConfiguration.class)))
				.thenAnswer(inv -> inv.getArgument(0));

		SystemConfiguration restored = service.rollbackSystemConfig("PRODUCT_1", 2);

		assertNotNull(restored);
		assertEquals("sys-001", restored.getId());
		assertEquals(6, restored.getVersion());
		verify(historyHelper).saveHistory(any(SystemConfiguration.class), any());
	}
}
