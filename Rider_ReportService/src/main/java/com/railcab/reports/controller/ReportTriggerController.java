package com.railcab.reports.controller;

import java.util.ArrayList;
import java.util.List;

import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.http.ResponseEntity;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.reports.constants.EnumHelper;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.dto.TriggerRequest;
import com.railcab.reports.exceptions.BadRequestException;
import com.railcab.reports.generation.external.ExternalReportExecutionService;
import com.railcab.reports.setup.reportsconfig.repository.ReportsConfigurationRepository;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.setup.reportsconfig.model.ReportsConfiguration;
import com.railcab.reports.setup.reportsconfig.model.SearchFilterRequest;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@RestController
@RequestMapping(ReportsConstants.API_REPORTS_V1)
@RequiredArgsConstructor
@Slf4j
public class ReportTriggerController {

    private final ReportsConfigurationRepository reportsConfigurationRepository;
    private final ExternalReportExecutionService externalReportExecutionService;

    @PostMapping("/trigger-report/external")
    public ResponseEntity<?> triggerReportExternal(@RequestBody TriggerRequest request) {
        // productName can come from top-level or requestObject.productName (acquiring format)
        String productName = StringUtils.hasText(request.getProductName())
            ? request.getProductName()
            : (request.getRequestObject() != null ? request.getRequestObject().getProductName() : null);

        String reportCode = request.getRequestObject() != null
            ? request.getRequestObject().getReportCode()
            : null;

        log.info("[EXTERNAL-TRIGGER] product={} reportCode={}", productName, reportCode);

        validateRequest(productName, reportCode, request);

        ReportsConfiguration config = reportsConfigurationRepository
            .findByProductNameAndReportCode(productName, reportCode).orElse(null);

        if (config == null || CollectionUtils.isEmpty(config.getReportSpecifications())) {
            throw new BadRequestException(
                "No report spec found for reportCode='" + reportCode + "' product='" + productName + "'",
                ReportsConstants.USER_CODE_GENERATION_ERROR);
        }

        ReportSpec spec = null;
        for (ReportSpec s : config.getReportSpecifications()) {
            if (reportCode.equals(s.getReportCode())) {
                spec = s;
                break;
            }
        }
        if (spec == null) {
            throw new BadRequestException(
                "No report spec found for reportCode='" + reportCode + "'",
                ReportsConstants.USER_CODE_GENERATION_ERROR);
        }

        // explicit filters from requestObject take priority
        List<TriggerRequest.FilterEntry> incoming = request.getRequestObject().getFilters();
        if (!CollectionUtils.isEmpty(incoming)) {
            List<SearchFilterRequest> overrideFilters = new ArrayList<>();
            for (TriggerRequest.FilterEntry entry : incoming) {
                SearchFilterRequest sfr = new SearchFilterRequest();
                sfr.setFieldName(entry.getFieldName());
                sfr.setOperator(entry.getOperator());
                sfr.setFieldValue(entry.getFieldValue());
                if (StringUtils.hasText(entry.getFieldType())) {
                    sfr.setFieldType(entry.getFieldType());
                }
                overrideFilters.add(sfr);
            }
            spec.setFilters(overrideFilters);
            spec.setFiltersRequired(true);
            log.info("[EXTERNAL-TRIGGER] Overriding {} filter(s) on spec '{}'", overrideFilters.size(), reportCode);
        } else if (request.getSearchQuery() != null) {
            // acquiring format: flatten nested searchQuery group tree into filters
            List<SearchFilterRequest> queryFilters = flattenSearchQuery(request.getSearchQuery());
            if (!queryFilters.isEmpty()) {
                spec.setFilters(queryFilters);
                spec.setFiltersRequired(true);
                log.info("[EXTERNAL-TRIGGER] Mapped {} filter(s) from searchQuery on spec '{}'",
                    queryFilters.size(), reportCode);
            }
        }

        String mid = request.getRequestObject().getMid();
        if (StringUtils.hasText(mid)) {
            spec.setMerchantSpecific(true);
            spec.setMerchantIds(java.util.List.of(mid));
            spec.setMerchantSelectionType(EnumHelper.MerchantSelectionType.SPECIFIC);
            log.info("[EXTERNAL-TRIGGER] MerchantId override: {}", mid);
        }

        // fileType (or downloadType alias) drives the report format — e.g. "CSV", "XLSX"
        if (StringUtils.hasText(request.getFileType())) {
            try {
                EnumHelper.ReportFormatEnum fmt =
                    EnumHelper.ReportFormatEnum.valueOf(request.getFileType().toUpperCase());
                spec.setReportFormat(fmt);
                log.info("[EXTERNAL-TRIGGER] Report format set to '{}' from fileType", fmt);
            } catch (IllegalArgumentException ex) {
                log.warn("[EXTERNAL-TRIGGER] Unknown fileType '{}', using spec default",
                    request.getFileType());
            }
        }

        return externalReportExecutionService.triggerReport(spec, productName, mid);
    }

    private void validateRequest(String productName, String reportCode, TriggerRequest request) {
        if (!StringUtils.hasText(productName)) {
            throw new BadRequestException(
                "productName is required (send at top level or inside requestObject)",
                ReportsConstants.USER_CODE_GENERATION_ERROR);
        }
        if (request.getRequestObject() == null || !StringUtils.hasText(reportCode)) {
            throw new BadRequestException("requestObject.reportCode is required",
                ReportsConstants.USER_CODE_GENERATION_ERROR);
        }
    }

    private List<SearchFilterRequest> flattenSearchQuery(TriggerRequest.SearchQuery searchQuery) {
        if (searchQuery == null || searchQuery.getGroup() == null) return new ArrayList<>();
        List<SearchFilterRequest> result = new ArrayList<>();
        collectLeaves(searchQuery.getGroup(), result);
        return result;
    }

    private void collectLeaves(TriggerRequest.Group group, List<SearchFilterRequest> result) {
        if (group == null) return;
        if (StringUtils.hasText(group.getField())) {
            SearchFilterRequest sfr = new SearchFilterRequest();
            sfr.setFieldName(group.getField());
            sfr.setOperator(group.getOperator());
            sfr.setFieldValue(group.getValue());
            result.add(sfr);
        }
        if (!CollectionUtils.isEmpty(group.getGroup())) {
            for (TriggerRequest.Group child : group.getGroup()) {
                collectLeaves(child, result);
            }
        }
    }
}
 