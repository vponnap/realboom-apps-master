package com.railcab.reports.setup.stats.controller;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.dao.DataAccessException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.exceptions.DataNotFoundException;
import com.railcab.reports.exceptions.MalformedRequestException;
import com.railcab.reports.exceptions.ServiceOperationException;
import com.railcab.reports.setup.stats.dto.ActiveProductResponse;
import com.railcab.reports.setup.stats.dto.SwitchPieChartResVO;
import com.railcab.reports.setup.stats.dto.SwitchStatsReqVO;
import com.railcab.reports.setup.stats.service.StatsService;
import com.railcab.reports.util.web.ApiResponseHelper;
import com.railcab.reports.util.HelperUtil;
import com.railcab.reports.util.web.RequestMapperUtil;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * REST controller responsible for generating statistical insights and analytics
 * related to reports processed by the Reports module.
 * <p>
 * This controller provides endpoints to fetch:
 * </p>
 * <ul>
 * <li>Today's report counts categorized by type</li>
 * <li>Active products for the current day</li>
 * <li>Delivery channel performance statistics (Success vs Failed)</li>
 * <li>Unified analytics across reports</li>
 * </ul>
 *
 * <p>
 * All inputs are wrapped inside {@link CommonRequestObject}, and all outputs
 * use {@link CommonResponseObject} for consistent API formatting.
 * </p>
 */
@Slf4j
@RestController
@RequestMapping(ReportsConstants.API_STATS)
@RequiredArgsConstructor
public class StatsController {

	private final StatsService reportsMetadataService;

	private final HelperUtil helper;

	/**
	 * Returns today's total report count grouped by type (SUCCESS, FAILED, etc.).
	 * <p>
	 * The request body must contain filters such as product name and date range
	 * wrapped inside {@link SwitchStatsReqVO}.
	 * </p>
	 *
	 * <h3>Example Request:</h3>
	 *
	 * <pre>
	 * {
	 *   "requestObject": {
	 *       "productName": "Switch",
	 *       "fromDate": "2025-01-10",
	 *       "toDate": "2025-01-10"
	 *   }
	 * }
	 * </pre>
	 *
	 * @param commonRequestObject wrapper containing filters for analytics
	 * @return response with total counts mapped by reportType or 404 if none found
	 * @throws Exception
	 */
	@PostMapping(ReportsConstants.PATH_STATS_COUNT)
	public ResponseEntity<CommonResponseObject> getTodayReportsCount(
			@RequestBody CommonRequestObject commonRequestObject) throws Exception {
		helper.validateRequest(commonRequestObject, ReportsConstants.REQUEST_BODY_NULL);
		SwitchStatsReqVO statsReqVO = RequestMapperUtil.map(commonRequestObject, SwitchStatsReqVO.class);
		Map<String, Object> reportData = reportsMetadataService.getReportsCountByType(statsReqVO);
		if (reportData == null || reportData.isEmpty()) {
			throw new DataNotFoundException(ReportsConstants.ERR_NO_REPORT_COUNT_DATA);
		}
		return ApiResponseHelper.ok(reportData);
	}

	/**
	 * Retrieves a list of products that were active today (i.e., products that
	 * generated at least one report).
	 * <p>
	 * Useful for dashboard widgets showing real-time system activity.
	 * </p>
	 *
	 * @param commonRequestObject wrapper containing filter data
	 * @return list of active products or NOT_FOUND if none exist
	 */
	@PostMapping(ReportsConstants.PATH_STATS_ACTIVE_PRODUCTS)
	public ResponseEntity<CommonResponseObject> getTodayActiveProducts(
			@RequestBody CommonRequestObject commonRequestObject) {
		if (commonRequestObject.getRequestObject() == null) {
			throw new IllegalArgumentException(ReportsConstants.ERR_STATS_REQUEST_NULL);
		}
		SwitchStatsReqVO req = RequestMapperUtil.map(commonRequestObject, SwitchStatsReqVO.class);
		try {
			List<ActiveProductResponse> result = reportsMetadataService.getTodayActiveProducts(req);

			if (result == null || result.isEmpty()) {
				throw new DataNotFoundException(ReportsConstants.ERR_NO_ACTIVE_PRODUCTS);
			}
			return ApiResponseHelper.ok(result);
		} catch (DataAccessException ex) {
			throw new ServiceOperationException(ReportsConstants.ERR_DB_ERROR_ACTIVE_PRODUCTS, ex);
		}
	}

	/**
	 * Returns delivery channel performance metricsâ€”success and failure counts per
	 * channel.
	 *
	 * @param commonRequestObject wrapper containing filtering parameters
	 * @return structured pie chart response or INTERNAL_ERROR
	 */
	@PostMapping(ReportsConstants.PATH_STATS_DELIVERY_PERFORMANCE)
	public ResponseEntity<CommonResponseObject> getDeliveryChannelPerformance(
			@RequestBody CommonRequestObject commonRequestObject) {
		helper.validateRequest(commonRequestObject, ReportsConstants.REQUEST_BODY_NULL);
		SwitchStatsReqVO statsReqVO = RequestMapperUtil.map(commonRequestObject, SwitchStatsReqVO.class);
		List<Map<String, Object>> raw = reportsMetadataService.getDeliveryChannelPerformance(statsReqVO);
		if (raw == null || raw.isEmpty()) {
			throw new DataNotFoundException(ReportsConstants.ERR_NO_DELIVERY_CHANNEL_DATA_FOUND);
		}
		SwitchPieChartResVO response = buildPieChartResponse(raw);
		return ApiResponseHelper.ok(response);
	}

	/**
	 * Fetches unified analytics across reports.
	 *
	 * @param commonRequestObject wrapper containing filtering parameters
	 * @return consolidated analytics data map
	 * @throws Exception
	 * @throws IOException
	 * @throws MalformedRequestException
	 */
	@PostMapping(ReportsConstants.PATH_STATS_ANALYTICS)
	public ResponseEntity<CommonResponseObject> getReportsAnalytics(
			@RequestBody CommonRequestObject commonRequestObject)
			throws MalformedRequestException, IOException, Exception {
		helper.validateRequest(commonRequestObject, ReportsConstants.REQUEST_BODY_NULL);
		SwitchStatsReqVO statsReqVO = RequestMapperUtil.map(commonRequestObject, SwitchStatsReqVO.class);
		Map<String, Object> data = reportsMetadataService.getUnifiedReportAnalytics(statsReqVO);
		if (data == null || data.isEmpty()) {
			throw new DataNotFoundException(ReportsConstants.ERR_NO_ANALYTICS_DATA_FOUND);
		}
		return ApiResponseHelper.ok(data);
	}

	private SwitchPieChartResVO buildPieChartResponse(List<Map<String, Object>> raw) {
		SwitchPieChartResVO vo = new SwitchPieChartResVO();
		if (raw == null || raw.isEmpty()) {
			vo.setLabels(List.of());
			vo.setData(List.of());
			return vo;
		}
		List<String> labels = raw.stream().map(r -> (String) r.get(ReportsConstants.KEY_DELIVERY_CHANNEL))
				.collect(Collectors.toList());
		List<Long> success = raw.stream().map(r -> (Long) r.get(ReportsConstants.KEY_SUCCESS_COUNT))
				.collect(Collectors.toList());
		List<Long> failed = raw.stream().map(r -> (Long) r.get(ReportsConstants.KEY_FAILED_COUNT))
				.collect(Collectors.toList());
		Map<String, Object> successMap = new LinkedHashMap<>();
		successMap.put(ReportsConstants.SERIES_NAME, ReportsConstants.SERIES_SUCCESS);
		successMap.put(ReportsConstants.SERIES_DATA, success);
		Map<String, Object> failedMap = new LinkedHashMap<>();
		failedMap.put(ReportsConstants.SERIES_NAME, ReportsConstants.SERIES_FAILED);
		failedMap.put(ReportsConstants.SERIES_DATA, failed);
		vo.setLabels(labels);
		vo.setData(List.of(successMap, failedMap));
		return vo;
	}

}

