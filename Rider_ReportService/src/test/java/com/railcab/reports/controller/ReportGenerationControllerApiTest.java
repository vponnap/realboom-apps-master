package com.railcab.reports.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.web.servlet.MockMvc;

import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.archival.service.ArchivalSearchService;
import com.railcab.reports.configuration.security.RateLimitingProperties;
import com.railcab.reports.configuration.security.RateLimitService;
import com.railcab.reports.mongo.ReportsMongoTemplate;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.generation.controller.ReportGenerationController;
import com.railcab.reports.generation.metadata.model.ReportsMetadata;
import com.railcab.reports.setup.audit.service.AuditLogService;
import com.railcab.reports.generation.config.ReportConfigService;
import com.railcab.reports.generation.orchestration.ReportGenerationOrchestrator;
import com.railcab.reports.generation.metadata.ReportMetadataService;
import com.railcab.reports.generation.job.ReportJobCommandService;
import com.railcab.reports.generation.job.ReportJobQueryService;
import com.railcab.reports.observability.ReportsMetrics;
import com.railcab.reports.execution.ReportAccessScopeService;

@WebMvcTest(ReportGenerationController.class)
@AutoConfigureMockMvc(addFilters = false)
@org.springframework.context.annotation.Import(com.railcab.reports.TestSecurityBeans.class)
class ReportGenerationControllerApiTest {

	@Autowired
	private MockMvc mockMvc;

	@MockBean
	private ReportGenerationOrchestrator reportGenerationOrchestrator;

	@MockBean
	private ReportConfigService reportConfigService;

	@MockBean
	private ReportMetadataService reportMetadataService;

	@MockBean
	private ReportsMongoTemplate<ReportsMetadata> reportsMetaMongoTemplate;

	@MockBean
	private AuditLogService auditLogService;

	@MockBean
	private RateLimitService rateLimitService;

	@MockBean
	private RateLimitingProperties rateLimitingProperties;

	@MockBean
	private ArchivalSearchService archivalSearchService;

	@MockBean
	private ReportsMetrics reportsMetrics;

	@MockBean
	private ReportJobCommandService reportJobCommandService;

	@MockBean
	private ReportJobQueryService reportJobQueryService;

	@MockBean
	private ReportAccessScopeService reportAccessScopeService;

	@MockBean
	private com.railcab.reports.generation.etl.EtlReportTriggerService etlReportTriggerService;

	@Test
	void triggerReportShouldDelegateToOrchestrator() throws Exception {
		CommonResponseObject response = CommonResponseObject.buildResponse(true, ReportsConstants.REPORT_GENERATION_SUCCESS,
				Map.of("status", "ok"), 200, Instant.now());
		doReturn(ResponseEntity.ok(response)).when(reportGenerationOrchestrator).triggerReport(any());

		String payload = """
				{
				  "productName": "PRODUCT_1",
				  "requestObject": {
				    "outputFileName": "daily-report"
				  }
				}
				""";

		mockMvc.perform(post(ReportsConstants.API_REPORTS_V1 + ReportsConstants.PATH_TRIGGER_REPORT)
				.contentType(MediaType.APPLICATION_JSON)
				.content(payload))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.success").value(true));

		verify(reportGenerationOrchestrator).triggerReport(any());
	}

	@Test
	void createJobShouldReturnBadRequestWhenRequestObjectMissing() throws Exception {
		CommonResponseObject response = CommonResponseObject.buildResponse(false, ReportsConstants.INVALID_REQUEST,
				null, 400, Instant.now());
		doReturn(ResponseEntity.badRequest().body(response)).when(reportJobCommandService).enqueueReportJob(any());

		mockMvc.perform(post(ReportsConstants.API_REPORTS_V1 + ReportsConstants.PATH_JOBS)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"productName\":\"PRODUCT_1\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.success").value(false))
				.andExpect(jsonPath("$.message").value(ReportsConstants.INVALID_REQUEST));
	}

	@Test
	void inqShouldDelegateToReportJobQueryService() throws Exception {
		CommonResponseObject response = CommonResponseObject.buildResponse(true, ReportsConstants.JOB_LOG_FETCH_SUCCESS,
				Map.of("id", "job-123"), 200, Instant.now());
		doReturn(ResponseEntity.ok(response)).when(reportJobQueryService).getById(any());

		mockMvc.perform(post(ReportsConstants.API_REPORTS_V1 + ReportsConstants.PATH_INQ)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"id\":\"job-123\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.success").value(true))
				.andExpect(jsonPath("$.message").value(ReportsConstants.JOB_LOG_FETCH_SUCCESS));

		verify(reportJobQueryService).getById(any());
	}
}
