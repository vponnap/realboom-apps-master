package com.railcab.reports.dashboard.model;

import java.io.Serializable;
import java.time.Instant;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.railcab.reports.constants.EnumHelper.AggregationType;
import com.railcab.reports.constants.EnumHelper.ChartType;
import com.railcab.reports.constants.EnumHelper.FrequencyEnum;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class DashboardWidgetConfig implements Serializable {

	private static final long serialVersionUID = 1L;

	/* ================= BASIC IDENTITY ================= */

	private String widgetId;
	private String widgetName;
	private String description;

	/* ================= CONTEXT ================= */

	private String productCode; // REPORT_HUB, ACQUIRING, BBPS, SWITCH
	private String tenantId;
	private String merchantId;
	private String dateField;

	/* ================= DATA SOURCE ================= */

	private String sourceCollection; // ReportsMetadata, TransactionEntries

	/* ================= METRIC CONFIG ================= */

	private String groupByField; // finalDeliveryChannel, reportFormat, status
	private AggregationType aggregationType; // COUNT, SUM, AVG, PERCENT
	private String aggregationField; // amount, txnValue (for SUM/AVG)

	/* ================= FILTERS ================= */

	private List<WidgetFilter> filters;

	/* ================= TIME ================= */

	private FrequencyEnum frequency; // TODAY, LAST_7_DAYS, CUSTOM
	private String fromDate; // optional if CUSTOM
	private String toDate;

	/* ================= VISUAL ================= */

	private ChartType chartType; // BAR, PIE, LINE, AREA, KPI, TABLE

	/* ================= LAYOUT (UI ONLY) ================= */

	private Integer positionX;
	private Integer positionY;
	private Integer width;
	private Integer height;

	/* ================= CONTROL & AUDIT ================= */

	private Boolean active;

	private String createdBy;

	@JsonIgnore
	private Instant createdAt;
	private String lastModifiedBy;
	@JsonIgnore
	private Instant lastModifiedAt;
}
