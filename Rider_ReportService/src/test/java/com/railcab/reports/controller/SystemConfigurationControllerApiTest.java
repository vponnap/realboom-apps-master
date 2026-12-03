package com.railcab.reports.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.archival.service.ArchivalSearchService;
import com.railcab.reports.configuration.security.RateLimitingProperties;
import com.railcab.reports.configuration.security.RateLimitService;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.setup.audit.service.AuditLogService;
import com.railcab.reports.setup.customfield.service.CustomFieldConfigService;
import com.railcab.reports.setup.reportsconfig.service.ReportsConfigurationService;
import com.railcab.reports.setup.systemconfig.controller.SystemConfigurationController;
import com.railcab.reports.setup.systemconfig.service.SystemConfigurationService;
import com.railcab.reports.setup.templateconfig.service.TemplateConfigService;
import com.railcab.reports.datasources.factory.DataSourceFactory;

@WebMvcTest(SystemConfigurationController.class)
@AutoConfigureMockMvc(addFilters = false)
@org.springframework.context.annotation.Import(com.railcab.reports.TestSecurityBeans.class)
class SystemConfigurationControllerApiTest {

	@Autowired
	private MockMvc mockMvc;

	@MockBean
	private SystemConfigurationService systemConfigurationService;

	@MockBean
	private CustomFieldConfigService customFieldConfigService;

	@MockBean
	private TemplateConfigService templateConfigService;

	@MockBean
	private ReportsConfigurationService reportsConfigurationService;

	@MockBean
	private DataSourceFactory dataSourceFactory;

	@MockBean
	private AuditLogService auditLogService;

	@MockBean
	private RateLimitService rateLimitService;

	@MockBean
	private RateLimitingProperties rateLimitingProperties;

	@MockBean
	private ArchivalSearchService archivalSearchService;

	@Test
	void createShouldReturnBadRequestWhenRequestObjectMissing() throws Exception {
		mockMvc.perform(post(ReportsConstants.API_SYSTEMCONFIG + ReportsConstants.PATH_CREATE)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.success").value(false))
				.andExpect(jsonPath("$.message").value(ReportsConstants.INVALID_REQUEST));
	}

	@Test
	void createShouldReturnCreatedWhenPayloadIsValid() throws Exception {
		SystemConfiguration created = new SystemConfiguration();
		created.setId("cfg-001");
		created.setProductName("PRODUCT_1");

		when(systemConfigurationService.createOrUpdateSystemConfiguration(any(SystemConfiguration.class), eq(null), eq(null)))
				.thenReturn(created);

		String payload = """
				{
				  "requestObject": {
				    "productName": "PRODUCT_1"
				  }
				}
				""";

		mockMvc.perform(post(ReportsConstants.API_SYSTEMCONFIG + ReportsConstants.PATH_CREATE)
				.contentType(MediaType.APPLICATION_JSON)
				.content(payload))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.success").value(true))
				.andExpect(jsonPath("$.message").value(ReportsConstants.SYSTEM_CONFIG_CREATE_SUCCESS))
				.andExpect(jsonPath("$.responseObject.productName").value("PRODUCT_1"));
	}

	@Test
	void getByIdShouldReturnNotFoundWhenRecordIsMissing() throws Exception {
		when(systemConfigurationService.getById("cfg-404", null)).thenReturn(Optional.empty());

		String payload = """
				{
				  "requestObject": {
				    "id": "cfg-404"
				  }
				}
				""";

		mockMvc.perform(post(ReportsConstants.API_SYSTEMCONFIG + ReportsConstants.PATH_INQ)
				.contentType(MediaType.APPLICATION_JSON)
				.content(payload))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.success").value(false));
	}

	@Test
	void rollbackShouldReturnBadRequestForInvalidVersion() throws Exception {
		mockMvc.perform(put(ReportsConstants.API_SYSTEMCONFIG + "/PRODUCT_1/rollback/0")
				.contentType(MediaType.APPLICATION_JSON))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.success").value(false))
				.andExpect(jsonPath("$.message").value(ReportsConstants.VERSION_POSITIVE_MSG));
	}
}
