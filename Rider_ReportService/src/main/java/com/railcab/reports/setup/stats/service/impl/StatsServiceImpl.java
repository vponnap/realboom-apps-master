package com.railcab.reports.setup.stats.service.impl;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.railcab.reports.constants.EnumHelper.FileStatusEnum;
import com.railcab.reports.constants.EnumHelper.FrequencyEnum;
import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.exceptions.MalformedRequestException;
import com.railcab.reports.generation.metadata.model.ReportsMetadata;
import com.railcab.reports.generation.metadata.repository.ReportsMetadataRepository;
import com.railcab.reports.setup.stats.dto.ActiveProductResponse;
import com.railcab.reports.setup.stats.dto.SwitchStatsReqVO;
import com.railcab.reports.setup.stats.service.StatsService;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
public class StatsServiceImpl implements StatsService {

	private final ReportsMetadataRepository reportsMetadataRepository;

	private final Clock clock;

	@Autowired
	public StatsServiceImpl(ReportsMetadataRepository reportsMetadataRepository) {
		this(reportsMetadataRepository, Clock.system(ZoneId.of(ReportsConstants.ZONE_ASIA_KOLKATA)));
	}

	StatsServiceImpl(ReportsMetadataRepository reportsMetadataRepository, Clock clock) {
		this.reportsMetadataRepository = reportsMetadataRepository;
		this.clock = clock;
	}

	/**
	 * The reports queued in the period the frequency names, up to and including today (business day, Asia/Kolkata): today for
	 * the last 24 hours, the last 7 or 30 days, the current month or year. Read from the report service's own store, so the
	 * figures are exact the moment a report is saved. Any other frequency is refused.
	 */
	private List<ReportsMetadata> fetchReports(FrequencyEnum frequency) {
		ZoneId zone = ZoneId.of(ReportsConstants.ZONE_ASIA_KOLKATA);
		LocalDate today = LocalDate.now(clock.withZone(zone));
		LocalDate startDate;
		if (frequency == FrequencyEnum.LAST_24_HOURS) {
			startDate = today;
		} else if (frequency == FrequencyEnum.LAST_7_DAYS) {
			startDate = today.minusDays(6);
		} else if (frequency == FrequencyEnum.LAST_30_DAYS) {
			startDate = today.minusDays(29);
		} else if (frequency == FrequencyEnum.CURRENT_MONTH) {
			startDate = today.withDayOfMonth(1);
		} else if (frequency == FrequencyEnum.CURRENT_YEAR) {
			startDate = today.withDayOfYear(1);
		} else {
			throw new IllegalArgumentException(ReportsConstants.ERR_UNSUPPORTED_FREQUENCY + frequency);
		}
		Instant from = startDate.atStartOfDay(zone).toInstant();
		Instant to = today.plusDays(1).atStartOfDay(zone).toInstant();
		List<ReportsMetadata> found = reportsMetadataRepository.findQueuedBetween(from, to);
		return found == null ? Collections.emptyList() : found;
	}

	public Map<String, Object> getReportsCountByType(SwitchStatsReqVO req) throws Exception {
		List<ReportsMetadata> filtered = fetchReports(req.getFrequencyEnum());
		long totalGenerated = filtered.size();
		long totalFailed = filtered.stream().filter(r -> r.getFileStatus() == FileStatusEnum.FAILED).count();
		long csvGenerated = filtered.stream().filter(r -> r.getReportFormat() == ReportFormatEnum.CSV).count();
		long csvFailed = filtered.stream()
				.filter(r -> r.getReportFormat() == ReportFormatEnum.CSV && r.getFileStatus() == FileStatusEnum.FAILED)
				.count();
		long xlsxGenerated = filtered.stream().filter(r -> r.getReportFormat() == ReportFormatEnum.XLSX).count();
		long xlsxFailed = filtered.stream()
				.filter(r -> r.getReportFormat() == ReportFormatEnum.XLSX && r.getFileStatus() == FileStatusEnum.FAILED)
				.count();
		long pdfGenerated = filtered.stream().filter(r -> r.getReportFormat() == ReportFormatEnum.PDF).count();
		long pdfFailed = filtered.stream()
				.filter(r -> r.getReportFormat() == ReportFormatEnum.PDF && r.getFileStatus() == FileStatusEnum.FAILED)
				.count();
		Map<String, Object> result = new HashMap<>();
		result.put(ReportsConstants.CSV_GENERATED_COUNT, csvGenerated);
		result.put(ReportsConstants.CSV_FAILED_COUNT, csvFailed);
		result.put(ReportsConstants.XLSX_GENERATED_COUNT, xlsxGenerated);
		result.put(ReportsConstants.XLSX_FAILED_COUNT, xlsxFailed);
		result.put(ReportsConstants.PDF_GENERATED_COUNT, pdfGenerated);
		result.put(ReportsConstants.PDF_FAILED_COUNT, pdfFailed);
		result.put(ReportsConstants.TOTAL_REPORTS_GENERATED, totalGenerated);
		result.put(ReportsConstants.TOTAL_REPORTS_FAILED, totalFailed);
		return result;
	}

	public List<ActiveProductResponse> getTodayActiveProducts(SwitchStatsReqVO req) {
		try {
			List<ReportsMetadata> reports = fetchReports(req.getFrequencyEnum());
			ZoneId zone = ZoneId.of(ReportsConstants.ZONE_ASIA_KOLKATA);
			LocalDate today = LocalDate.now(zone);
			LocalDate startDate;
			LocalDate endDate = today;
			switch (req.getFrequencyEnum()) {
			case LAST_24_HOURS:
				startDate = today.minusDays(1);
				break;
			case LAST_7_DAYS:
				startDate = today.minusDays(6);
				break;
			case LAST_30_DAYS:
				startDate = today.minusDays(29);
				break;
			case CURRENT_MONTH:
				startDate = today.withDayOfMonth(1);
				break;
			case CURRENT_YEAR:
				startDate = today.withDayOfYear(1);
				break;
			default:
				throw new IllegalArgumentException(ReportsConstants.ERR_UNSUPPORTED_FREQUENCY + req.getFrequencyEnum());
			}
			if (reports == null || reports.isEmpty()) {
				return List.of();
			}
			List<ReportsMetadata> filtered = reports.stream().filter(r -> {
				try {
					if (r.getFileGeneratedDate() == null)
						return false;
					LocalDate fileDate = LocalDate.parse(r.getFileGeneratedDate().trim());
					return !fileDate.isBefore(startDate) && !fileDate.isAfter(endDate);
				} catch (Exception e) {
					return false;
				}
			}).toList();
			if (filtered.isEmpty())
				return List.of();
			Map<String, List<ReportsMetadata>> grouped = filtered.stream()
					.collect(Collectors.groupingBy(ReportsMetadata::getProductName));
			List<ActiveProductResponse> result = new ArrayList<>();
			for (var entry : grouped.entrySet()) {
				String product = entry.getKey();
				List<ReportsMetadata> productReports = entry.getValue();
				long total = productReports.size();
				long success = productReports.stream()
						.filter(r -> r.getDeliveryStatus() != null
								&& (ReportsConstants.DELIVERY_STATUS_SENT.equalsIgnoreCase(r.getDeliveryStatus().name())
										|| ReportsConstants.DELIVERY_STATUS_UPLOADED
												.equalsIgnoreCase(r.getDeliveryStatus().name())))
						.count();
				double successRate = total > 0 ? (success * 100.0 / total) : 0;
				String deliveryChannel = null;
//				String deliveryChannel = productReports.stream()
//						.map(r -> r.getDeliveryChannel() != null ? r.getDeliveryChannel().name()
//								: ReportsConstants.DELIVERY_STATUS_UNKNOWN)
//						.findFirst().orElse(ReportsConstants.DELIVERY_STATUS_UNKNOWN);
				result.add(new ActiveProductResponse(product, deliveryChannel, total, Math.round(successRate)));
			}
			result.sort(Comparator.comparingDouble(ActiveProductResponse::getSuccessRate).reversed());
			return result;
		} catch (Exception e) {
			log.error(ReportsConstants.LOG_STATS_ERROR, e);
			return List.of();
		}
	}

	public Map<String, Object> buildReportsByTwoHourSlots(SwitchStatsReqVO req) throws Exception {
		ReportFormatEnum requestedFormat = req.getReportFormat();
		FrequencyEnum freq = req.getFrequencyEnum();
		List<ReportsMetadata> allReports = fetchReports(freq);
		List<ReportsMetadata> reports = allReports.stream().filter(r -> r.getReportFormat() == requestedFormat)
				.collect(Collectors.toList());
		List<String> labels;
		int bucketCount;
		switch (freq) {
		case LAST_24_HOURS:
			labels = ReportsConstants.SLOT_LABELS_24_HOURS;
			bucketCount = ReportsConstants.BUCKET_COUNT_24_HOURS;
			break;
		case LAST_7_DAYS:
			labels = ReportsConstants.WEEK_DAYS;
			bucketCount = ReportsConstants.BUCKET_COUNT_7_DAYS;
			break;
		case CURRENT_MONTH:
		case LAST_30_DAYS:
			labels = ReportsConstants.MONTH_WEEKS;
			bucketCount = ReportsConstants.BUCKET_COUNT_MONTH;
			break;
		case CURRENT_YEAR:
			labels = ReportsConstants.MONTHS;
			bucketCount = ReportsConstants.BUCKET_COUNT_YEAR;
			break;
		default:
			throw new MalformedRequestException(ReportsConstants.ERR_UNSUPPORTED_FREQUENCY);
		}
		int[] successArray = new int[bucketCount];
		int[] failureArray = new int[bucketCount];
		DateTimeFormatter tf = DateTimeFormatter.ofPattern(ReportsConstants.TIME_FORMAT_HH_MM_SS);
		DateTimeFormatter df = DateTimeFormatter.ofPattern(ReportsConstants.DATE_FORMAT_YYYY_MM_DD);
		for (ReportsMetadata report : reports) {
			try {
				LocalDate reportDate = LocalDate.parse(report.getFileGeneratedDate(), df);
				int bucketIndex = 0;
				switch (freq) {
				case LAST_24_HOURS:
					LocalTime time = LocalTime.parse(report.getFileGeneratedTime(), tf);
					bucketIndex = (time.getHour() * 60 + time.getMinute()) / ReportsConstants.TWO_HOUR_MINUTES;
					if (bucketIndex >= bucketCount)
						bucketIndex = bucketCount - 1;
					break;
				case LAST_7_DAYS:
					DayOfWeek dow = reportDate.getDayOfWeek();
					bucketIndex = dow.getValue() - 1;
					break;
				case CURRENT_MONTH:
				case LAST_30_DAYS:
					int day = reportDate.getDayOfMonth();
					bucketIndex = (day - 1) / ReportsConstants.DAYS_IN_WEEK;
					if (bucketIndex >= bucketCount)
						bucketIndex = bucketCount - 1;
					break;
				case CURRENT_YEAR:
					bucketIndex = reportDate.getMonthValue() - 1;
					break;
				}
				if (report.getFileStatus() == FileStatusEnum.FAILED) {
					failureArray[bucketIndex]++;
				} else {
					successArray[bucketIndex]++;
				}
			} catch (Exception e) {
				log.warn(ReportsConstants.LOG_STATS_BUCKET_FAILED, report.getId(), e);
			}
		}
		Map<String, Object> successMap = new LinkedHashMap<>();
		successMap.put(ReportsConstants.KEY_NAME, ReportsConstants.RESULT_SUCCESS);
		successMap.put(ReportsConstants.KEY_TYPE, ReportsConstants.CHART_TYPE_AREA);
		successMap.put(ReportsConstants.KEY_DATA, Arrays.stream(successArray).boxed().collect(Collectors.toList()));
		Map<String, Object> failureMap = new LinkedHashMap<>();
		failureMap.put(ReportsConstants.KEY_NAME, ReportsConstants.RESULT_FAILURE);
		failureMap.put(ReportsConstants.KEY_TYPE, ReportsConstants.CHART_TYPE_AREA);
		failureMap.put(ReportsConstants.KEY_DATA, Arrays.stream(failureArray).boxed().collect(Collectors.toList()));
		Map<String, Object> response = new LinkedHashMap<>();
		response.put(ReportsConstants.KEY_LABELS, labels);
		response.put(ReportsConstants.KEY_DATA, List.of(successMap, failureMap));
		return response;
	}

	public List<Map<String, Object>> getDeliveryChannelPerformance(SwitchStatsReqVO req) {
		try {
			String today = LocalDate.now(ZoneId.of(ReportsConstants.ZONE_ASIA_KOLKATA)).toString();
			log.info(ReportsConstants.LOG_STATS_DELIVERY_FETCH, today);
			List<ReportsMetadata> allReports = fetchReports(req.getFrequencyEnum());
			if (allReports == null || allReports.isEmpty()) {
				return Collections.emptyList();
			}
			List<ReportsMetadata> reports = new ArrayList<>();
			for (ReportsMetadata rm : allReports) {
				reports.add(rm);
			}
			Map<String, List<ReportsMetadata>> groupedByChannel = new LinkedHashMap<>();
			for (ReportsMetadata rm : reports) {
				String key = "";
//				if (rm.getDeliveryChannel() != null) {
//					key = rm.getDeliveryChannel().name();
//				}
				groupedByChannel.computeIfAbsent(key, k -> new ArrayList<>()).add(rm);
			}
			List<Map<String, Object>> result = new ArrayList<>();
			for (Map.Entry<String, List<ReportsMetadata>> entry : groupedByChannel.entrySet()) {
				String deliveryChannel = entry.getKey();
				List<ReportsMetadata> list = entry.getValue();
				long successCount = 0;
				long failedCount = 0;
				for (ReportsMetadata rm : list) {
					if (rm.getDeliveryStatus() != null) {
						String status = rm.getDeliveryStatus().name();
						if (ReportsConstants.DELIVERY_STATUS_SENT.equalsIgnoreCase(status)
								|| ReportsConstants.DELIVERY_STATUS_UPLOADED.equalsIgnoreCase(status)) {
							successCount++;
						} else if (ReportsConstants.DELIVERY_STATUS_FAILED.equalsIgnoreCase(status)) {
							failedCount++;
						}
					}
				}
				Map<String, Object> channelStats = new LinkedHashMap<>();
				channelStats.put(ReportsConstants.KEY_DELIVERY_CHANNEL, deliveryChannel);
				channelStats.put(ReportsConstants.KEY_SUCCESS_COUNT, successCount);
				channelStats.put(ReportsConstants.KEY_FAILED_COUNT, failedCount);
				result.add(channelStats);
			}
			result.sort((a, b) -> {
				long x = (Long) a.get(ReportsConstants.KEY_SUCCESS_COUNT);
				long y = (Long) b.get(ReportsConstants.KEY_SUCCESS_COUNT);
				return Long.compare(y, x);
			});
			return result;
		} catch (Exception e) {
			log.error(ReportsConstants.LOG_STATS_DELIVERY_ERROR, e);
			return Collections.emptyList();
		}
	}

	public Map<String, Object> buildDeliveryChannelPerformance(SwitchStatsReqVO req) {
		List<Map<String, Object>> raw = getDeliveryChannelPerformance(req);
		if (raw == null || raw.isEmpty()) {
			return Map.of(ReportsConstants.KEY_LABELS, List.of(), ReportsConstants.KEY_DATA, List.of());
		}
		List<String> labels = raw.stream().map(r -> (String) r.get(ReportsConstants.KEY_DELIVERY_CHANNEL))
				.collect(Collectors.toList());
		List<Long> successList = raw.stream().map(r -> (Long) r.get(ReportsConstants.KEY_SUCCESS_COUNT))
				.collect(Collectors.toList());
		List<Long> failedList = raw.stream().map(r -> (Long) r.get(ReportsConstants.KEY_FAILED_COUNT))
				.collect(Collectors.toList());
		List<Map<String, Object>> dataList = new ArrayList<>();
		Map<String, Object> successMap = new LinkedHashMap<>();
		successMap.put(ReportsConstants.KEY_NAME, ReportsConstants.RESULT_SUCCESS);
		successMap.put(ReportsConstants.KEY_TYPE, ReportsConstants.CHART_TYPE_BAR);
		successMap.put(ReportsConstants.KEY_DATA, successList);
		dataList.add(successMap);
		Map<String, Object> failureMap = new LinkedHashMap<>();
		failureMap.put(ReportsConstants.KEY_NAME, ReportsConstants.RESULT_FAILED);
		failureMap.put(ReportsConstants.KEY_TYPE, ReportsConstants.CHART_TYPE_BAR);
		failureMap.put(ReportsConstants.KEY_DATA, failedList);
		dataList.add(failureMap);
		Map<String, Object> response = new LinkedHashMap<>();
		Map<String, Object> xaxisMap = new LinkedHashMap<>();
		xaxisMap.put(ReportsConstants.KEY_CATEGORIES, labels);
		response.put(ReportsConstants.KEY_XAXIS, xaxisMap);
		response.put(ReportsConstants.KEY_DATA, dataList);
		return response;
	}

	public Map<String, Object> getTodayReportTypeDistribution(SwitchStatsReqVO req) throws Exception {
		String today = LocalDate.now(ZoneId.of(ReportsConstants.ZONE_ASIA_KOLKATA)).toString();
		List<ReportsMetadata> allReports = fetchReports(req.getFrequencyEnum());
		List<ReportsMetadata> reportsToday = new ArrayList<>();
		for (ReportsMetadata rm : allReports) {
			reportsToday.add(rm);
		}
		long csv = 0;
		long xlsx = 0;
		long pdf = 0;
		for (ReportsMetadata rm : reportsToday) {
			if (rm.getReportFormat() != null) {
				String type = rm.getReportFormat().name();
				if (ReportsConstants.FORMAT_CSV.equalsIgnoreCase(type)) {
					csv++;
				} else if (ReportsConstants.FORMAT_XLSX.equalsIgnoreCase(type)) {
					xlsx++;
				} else if (ReportsConstants.FORMAT_PDF.equalsIgnoreCase(type)) {
					pdf++;
				}
			}
		}
		List<String> labels = Arrays.asList(ReportsConstants.FORMAT_CSV, ReportsConstants.FORMAT_XLSX,
				ReportsConstants.FORMAT_PDF);
		List<String> data = Arrays.asList(String.valueOf(csv), String.valueOf(xlsx), String.valueOf(pdf));
		Map<String, Object> response = new LinkedHashMap<>();
		response.put(ReportsConstants.KEY_LABELS, labels);
		response.put(ReportsConstants.KEY_DATA, data);
		return response;
	}

	public Map<String, Object> getUnifiedReportAnalytics(SwitchStatsReqVO req) throws Exception {
		switch (req.getGraphName()) {
		case DELIVERY_CHANNEL_PERFORMANCE:
			return buildDeliveryChannelPerformance(req);
		case REPORTS_BY_SLOTS:
			return buildReportsByTwoHourSlots(req);
		case REPORT_TYPE_DISTRIBUTION:
			return getTodayReportTypeDistribution(req);
		default:
			throw new IllegalArgumentException(ReportsConstants.ERR_UNSUPPORTED_GRAPH_NAME + req.getGraphName());
		}
	}

	public Criteria buildCriteriaByFrequency(FrequencyEnum frequency) {
		LocalDate today = LocalDate.now();
		LocalDate startDate;
		switch (frequency) {
		case LAST_24_HOURS:
			startDate = today.minusDays(1);
			break;
		case LAST_7_DAYS:
			startDate = today.minusDays(6);
			break;
		case LAST_30_DAYS:
			startDate = today.minusDays(29);
			break;
		case CURRENT_MONTH:
			startDate = today.withDayOfMonth(1);
			break;
		case CURRENT_YEAR:
			startDate = today.withDayOfYear(1);
			break;
		default:
			throw new IllegalArgumentException(ReportsConstants.ERR_UNSUPPORTED_FREQUENCY + frequency);
		}
		return Criteria.where(ReportsConstants.FIELD_FILE_GENERATED_DATE).gte(startDate.toString())
				.lte(today.toString());
	}

}
