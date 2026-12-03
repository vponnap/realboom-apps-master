package com.railcab.reports.generation.job;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.reports.archival.service.ArchivalLookupService;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.generation.config.ReportConfigService;
import com.railcab.reports.generation.manual.queue.MerchantReportJobService;
import com.railcab.reports.generation.metadata.model.ReportsMetadata;
import com.railcab.reports.generation.metadata.repository.ReportsMetadataRepository;
import com.railcab.reports.generation.orchestration.ReportGenerationOrchestrator;

/**
 * The Mongo-ObjectId-hex-string retry fallback previously exercised here now lives entirely
 * inside {@code ReportsMetadataMongoRepositoryAdapter#findById} (a Mongo-adapter-only concern,
 * invisible to this store-agnostic service) -- these tests exercise
 * {@code ReportJobServiceImpl} against the {@link ReportsMetadataRepository} port instead.
 */
class ReportJobServiceImplTest {

	private final ReportsMetadataRepository reportsMetadataRepository = mock(ReportsMetadataRepository.class);
	private final ArchivalLookupService archivalLookupService = mock(ArchivalLookupService.class);
	private final ReportJobServiceImpl service = new ReportJobServiceImpl(
			reportsMetadataRepository,
			new ObjectMapper(),
			mock(ReportGenerationOrchestrator.class),
			mock(ReportConfigService.class),
			mock(MerchantReportJobService.class),
			archivalLookupService);

	@Test
	void getByIdShouldAcceptMetadataIdAlias() {
		ReportsMetadata metadata = new ReportsMetadata();
		metadata.setId("metadata-123");
		when(reportsMetadataRepository.findById("metadata-123")).thenReturn(Optional.of(metadata));

		CommonRequestObject request = new CommonRequestObject();
		request.setRequestObject(Map.of(ReportsConstants.KEY_METADATA_ID, "metadata-123"));

		ResponseEntity<CommonResponseObject> response = service.getById(request);

		assertEquals(HttpStatus.OK, response.getStatusCode());
		assertNotNull(response.getBody());
		assertTrue(response.getBody().isSuccess());
		assertEquals(metadata, response.getBody().getResponseObject());
		verify(reportsMetadataRepository).findById("metadata-123");
	}

	@Test
	void getByIdShouldAcceptTopLevelMongoId() {
		ReportsMetadata metadata = new ReportsMetadata();
		metadata.setId("6a2151ce8c793546dc2027e7");
		when(reportsMetadataRepository.findById("6a2151ce8c793546dc2027e7")).thenReturn(Optional.of(metadata));

		CommonRequestObject request = new CommonRequestObject();
		request.setId("6a2151ce8c793546dc2027e7");

		ResponseEntity<CommonResponseObject> response = service.getById(request);

		assertEquals(HttpStatus.OK, response.getStatusCode());
		assertNotNull(response.getBody());
		assertTrue(response.getBody().isSuccess());
		assertEquals(metadata, response.getBody().getResponseObject());
		verify(reportsMetadataRepository).findById("6a2151ce8c793546dc2027e7");
	}

	@Test
	void getByIdShouldFallbackToArchivalLookupWhenHotStorageMisses() {
		ReportsMetadata metadata = new ReportsMetadata();
		metadata.setId("6a2159fa6685920ecfd59a53");
		when(reportsMetadataRepository.findById("6a2159fa6685920ecfd59a53")).thenReturn(Optional.empty());
		when(archivalLookupService.findByIdWithFallback(
				ReportsConstants.COLLECTION_REPORTS_METADATA,
				"6a2159fa6685920ecfd59a53",
				ReportsMetadata.class)).thenReturn(metadata);

		CommonRequestObject request = new CommonRequestObject();
		request.setRequestObject(Map.of(ReportsConstants.IDWITHOUTUNDESCRORE, "6a2159fa6685920ecfd59a53"));

		ResponseEntity<CommonResponseObject> response = service.getById(request);

		assertEquals(HttpStatus.OK, response.getStatusCode());
		assertNotNull(response.getBody());
		assertTrue(response.getBody().isSuccess());
		assertEquals(metadata, response.getBody().getResponseObject());
		verify(archivalLookupService).findByIdWithFallback(
				ReportsConstants.COLLECTION_REPORTS_METADATA,
				"6a2159fa6685920ecfd59a53",
				ReportsMetadata.class);
	}
}
