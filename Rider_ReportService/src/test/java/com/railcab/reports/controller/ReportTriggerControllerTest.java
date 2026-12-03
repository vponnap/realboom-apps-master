package com.railcab.reports.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.ResponseEntity;

import com.railcab.reports.constants.EnumHelper.MerchantSelectionType;
import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.dto.TriggerRequest;
import com.railcab.reports.exceptions.BadRequestException;
import com.railcab.reports.generation.external.ExternalReportExecutionService;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.setup.reportsconfig.model.ReportsConfiguration;
import com.railcab.reports.setup.reportsconfig.repository.ReportsConfigurationRepository;

class ReportTriggerControllerTest {

	private ReportsConfigurationRepository repository;
	private ExternalReportExecutionService executionService;
	private ReportTriggerController controller;
	private ReportSpec spec;

	@BeforeEach
	void setUp() {
		repository = mock(ReportsConfigurationRepository.class);
		executionService = mock(ExternalReportExecutionService.class);
		controller = new ReportTriggerController(repository, executionService);
		spec = new ReportSpec();
		spec.setReportCode("R1");
		ReportsConfiguration cfg = new ReportsConfiguration();
		cfg.setReportSpecifications(new ArrayList<>(List.of(spec)));
		when(repository.findByProductNameAndReportCode("PAY", "R1")).thenReturn(Optional.of(cfg));
		doReturn(ResponseEntity.ok("done")).when(executionService).triggerReport(any(), any(), any());
	}

	private static TriggerRequest request(String product, String code) {
		TriggerRequest r = new TriggerRequest();
		r.setProductName(product);
		TriggerRequest.RequestPayload p = new TriggerRequest.RequestPayload();
		p.setReportCode(code);
		r.setRequestObject(p);
		return r;
	}

	@Test
	void triggersTheMatchingSpecWithoutOverrides() {
		ResponseEntity<?> res = controller.triggerReportExternal(request("PAY", "R1"));
		assertEquals("done", res.getBody());
		verify(executionService).triggerReport(spec, "PAY", null);
		assertFalse(spec.isFiltersRequired());
	}

	@Test
	void productNameFallsBackToRequestObject() {
		TriggerRequest r = request(null, "R1");
		r.getRequestObject().setProductName("PAY");
		controller.triggerReportExternal(r);
		verify(executionService).triggerReport(spec, "PAY", null);
	}

	@Test
	void missingProductOrReportCodeIsRejectedBeforeAnyLookup() {
		BadRequestException noProduct = assertThrows(BadRequestException.class,
				() -> controller.triggerReportExternal(request(" ", "R1")));
		assertEquals(ReportsConstants.USER_CODE_GENERATION_ERROR, noProduct.getCode());
		assertThrows(BadRequestException.class, () -> controller.triggerReportExternal(request("PAY", "")));
		TriggerRequest noPayload = new TriggerRequest();
		noPayload.setProductName("PAY");
		assertThrows(BadRequestException.class, () -> controller.triggerReportExternal(noPayload));
		verifyNoInteractions(executionService);
	}

	@Test
	void unknownConfigOrSpecIsABadRequest() {
		when(repository.findByProductNameAndReportCode("PAY", "NOPE")).thenReturn(Optional.empty());
		assertThrows(BadRequestException.class, () -> controller.triggerReportExternal(request("PAY", "NOPE")));

		ReportsConfiguration empty = new ReportsConfiguration();
		empty.setReportSpecifications(List.of());
		when(repository.findByProductNameAndReportCode("PAY", "EMPTY")).thenReturn(Optional.of(empty));
		assertThrows(BadRequestException.class, () -> controller.triggerReportExternal(request("PAY", "EMPTY")));

		ReportSpec other = new ReportSpec();
		other.setReportCode("OTHER");
		ReportsConfiguration cfg = new ReportsConfiguration();
		cfg.setReportSpecifications(List.of(other));
		when(repository.findByProductNameAndReportCode("PAY", "MISSING")).thenReturn(Optional.of(cfg));
		assertThrows(BadRequestException.class, () -> controller.triggerReportExternal(request("PAY", "MISSING")));
		verifyNoInteractions(executionService);
	}

	@Test
	void explicitFiltersOverrideSpecFilters() {
		TriggerRequest r = request("PAY", "R1");
		TriggerRequest.FilterEntry e1 = new TriggerRequest.FilterEntry();
		e1.setFieldName("status");
		e1.setOperator("EQ");
		e1.setFieldValue("OK");
		e1.setFieldType("STRING");
		TriggerRequest.FilterEntry e2 = new TriggerRequest.FilterEntry();
		e2.setFieldName("amount");
		e2.setOperator("GT");
		e2.setFieldValue("5");
		r.getRequestObject().setFilters(List.of(e1, e2));

		controller.triggerReportExternal(r);

		assertTrue(spec.isFiltersRequired());
		assertEquals(2, spec.getFilters().size());
		assertEquals("STRING", spec.getFilters().get(0).getFieldType());
		assertNull(spec.getFilters().get(1).getFieldType());
		assertEquals("amount", spec.getFilters().get(1).getFieldName());
	}

	@Test
	void searchQueryLeavesAreFlattenedWhenNoExplicitFilters() {
		TriggerRequest r = request("PAY", "R1");
		TriggerRequest.Group leaf1 = new TriggerRequest.Group();
		leaf1.setField("a");
		leaf1.setOperator("EQ");
		leaf1.setValue("1");
		TriggerRequest.Group leaf2 = new TriggerRequest.Group();
		leaf2.setField("b");
		leaf2.setOperator("NE");
		leaf2.setValue("2");
		TriggerRequest.Group root = new TriggerRequest.Group();
		root.setGroup(new ArrayList<>(List.of(leaf1, leaf2)));
		root.getGroup().add(null);
		TriggerRequest.SearchQuery q = new TriggerRequest.SearchQuery();
		q.setGroup(root);
		r.setSearchQuery(q);

		controller.triggerReportExternal(r);

		assertEquals(List.of("a", "b"), spec.getFilters().stream().map(f -> f.getFieldName()).toList());
		assertTrue(spec.isFiltersRequired());
	}

	@Test
	void emptySearchQueryLeavesFiltersUntouched() {
		TriggerRequest r = request("PAY", "R1");
		r.setSearchQuery(new TriggerRequest.SearchQuery());
		controller.triggerReportExternal(r);
		assertNull(spec.getFilters());
		assertFalse(spec.isFiltersRequired());
	}

	@Test
	void merchantIdScopesTheSpecToThatMerchantOnly() {
		TriggerRequest r = request("PAY", "R1");
		r.getRequestObject().setMid("M-1");
		controller.triggerReportExternal(r);
		assertTrue(spec.isMerchantSpecific());
		assertEquals(List.of("M-1"), spec.getMerchantIds());
		assertEquals(MerchantSelectionType.SPECIFIC, spec.getMerchantSelectionType());
		verify(executionService).triggerReport(spec, "PAY", "M-1");
	}

	@Test
	void fileTypeSetsFormatAndUnknownTypeKeepsSpecDefault() {
		TriggerRequest r = request("PAY", "R1");
		r.setFileType("pdf");
		controller.triggerReportExternal(r);
		assertEquals(ReportFormatEnum.PDF, spec.getReportFormat());

		spec.setReportFormat(ReportFormatEnum.CSV);
		r.setFileType("docx");
		controller.triggerReportExternal(r);
		assertEquals(ReportFormatEnum.CSV, spec.getReportFormat());
		ArgumentCaptor<ReportSpec> c = ArgumentCaptor.forClass(ReportSpec.class);
		verify(executionService, org.mockito.Mockito.times(2)).triggerReport(c.capture(), eq("PAY"), eq(null));
	}
}
