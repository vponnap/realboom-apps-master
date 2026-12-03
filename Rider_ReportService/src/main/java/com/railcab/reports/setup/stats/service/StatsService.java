package com.railcab.reports.setup.stats.service;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import org.springframework.data.mongodb.core.query.Criteria;

import com.railcab.reports.constants.EnumHelper.FrequencyEnum;
import com.railcab.reports.exceptions.MalformedRequestException;
import com.railcab.reports.setup.stats.dto.ActiveProductResponse;
import com.railcab.reports.setup.stats.dto.SwitchStatsReqVO;

/**
 * Service responsible for generating analytics, statistics, and performance
 * insights for the Reporting Engine and Switch Operations.
 *
 * <p>
 * This service provides aggregated metrics such as:
 * <ul>
 * <li>Report counts by type</li>
 * <li>Hourly slot-based report analytics</li>
 * <li>Delivery channel performance metrics</li>
 * <li>Active products for the current day</li>
 * <li>Unified report analytics combining multiple KPIs</li>
 * </ul>
 *
 * All methods rely on {@link SwitchStatsReqVO} for filters such as productName,
 * date range, frequency, and channel information.
 */
public interface StatsService {

	/**
	 * Returns the total number of reports grouped by report type (e.g., GENERAL,
	 * SUMMARY, DETAILED_SUMMARY) for the given request parameters.
	 *
	 * @param req filter criteria containing productName, date range, etc.
	 * @return a map containing report type → count.
	 * @throws Exception if data retrieval or aggregation fails.
	 */
	Map<String, Object> getReportsCountByType(SwitchStatsReqVO req) throws Exception;

	/**
	 * Returns a list of active products for today's date based on reporting
	 * activity.
	 *
	 * @param req filter criteria containing productName and date settings.
	 * @return list of active product responses for today.
	 */
	List<ActiveProductResponse> getTodayActiveProducts(SwitchStatsReqVO req);

	/**
	 * Builds a 2-hour slot–based report distribution, such as:
	 * 
	 * <pre>
	 * 00:00 - 02:00 → 150 reports
	 * 02:00 - 04:00 → 220 reports
	 * ...
	 * </pre>
	 *
	 * @param req filter parameters including date, product, and frequency.
	 * @return a map representing slot → report count.
	 * @throws MalformedRequestException if the request contains invalid filters.
	 * @throws IOException               if any downstream operation fails.
	 * @throws Exception                 for any general processing errors.
	 */
	Map<String, Object> buildReportsByTwoHourSlots(SwitchStatsReqVO req)
			throws MalformedRequestException, IOException, Exception;

	/**
	 * Retrieves delivery channel performance metrics (SMTP, MAILGUN, SFTP, etc.)
	 * based on success/failure counts and execution duration.
	 *
	 * @param req filter criteria including product and date range.
	 * @return a list of performance metric maps keyed by delivery channel.
	 */
	List<Map<String, Object>> getDeliveryChannelPerformance(SwitchStatsReqVO req);

	/**
	 * Builds a structured delivery channel performance report including:
	 * <ul>
	 * <li>Success/Failure ratios</li>
	 * <li>Average delivery time</li>
	 * <li>Error type distribution</li>
	 * </ul>
	 *
	 * @param req the input request parameters for filtering.
	 * @return a structured performance summary map.
	 */
	Map<String, Object> buildDeliveryChannelPerformance(SwitchStatsReqVO req);

	/**
	 * Returns the report type distribution for today's date, e.g., GENERAL → 120,
	 * SUMMARY → 40, DETAILED_SUMMARY → 10.
	 *
	 * @param req filter parameters including product name.
	 * @return a map of report type → count for today.
	 * @throws MalformedRequestException if the request contains invalid filters.
	 * @throws IOException               in case of downstream I/O issues.
	 * @throws Exception                 for general failures.
	 */
	Map<String, Object> getTodayReportTypeDistribution(SwitchStatsReqVO req)
			throws MalformedRequestException, IOException, Exception;

	/**
	 * Provides consolidated analytics across multiple metrics such as:
	 * <ul>
	 * <li>Total reports today</li>
	 * <li>Success rate per delivery channel</li>
	 * <li>Hourly trends</li>
	 * <li>Report type distribution</li>
	 * </ul>
	 *
	 * @param req the request carrying filter parameters.
	 * @return a unified analytics map containing multiple aggregated KPIs.
	 * @throws MalformedRequestException if the incoming request is invalid.
	 * @throws IOException               for any read/write issues during
	 *                                   processing.
	 * @throws Exception                 for general execution errors.
	 */
	Map<String, Object> getUnifiedReportAnalytics(SwitchStatsReqVO req)
			throws MalformedRequestException, IOException, Exception;

	/**
	 * Builds a MongoDB {@link Criteria} query object based on the provided report
	 * frequency (DAILY, WEEKLY, MONTHLY, HOURLY etc.).
	 *
	 * <p>
	 * This is used to dynamically filter records by date windows.
	 *
	 * @param frequency the reporting frequency enum.
	 * @return a MongoDB Criteria object for querying records.
	 */
	Criteria buildCriteriaByFrequency(FrequencyEnum frequency);
}

