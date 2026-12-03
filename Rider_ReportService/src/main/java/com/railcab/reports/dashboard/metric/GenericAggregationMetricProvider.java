package com.railcab.reports.dashboard.metric;

import java.util.List;
import java.util.Map;

import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.aggregation.GroupOperation;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.stereotype.Service;

import com.railcab.reports.constants.EnumHelper.AggregationType;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.dashboard.model.DashboardWidgetConfig;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
public class GenericAggregationMetricProvider {

	private final org.springframework.beans.factory.ObjectProvider<MongoTemplate> mongoTemplateProvider;

	private final FilterCriteriaBuilder filterBuilder;

	public GenericAggregationMetricProvider(org.springframework.beans.factory.ObjectProvider<MongoTemplate> mongoTemplateProvider, FilterCriteriaBuilder filterBuilder) {
		this.mongoTemplateProvider = mongoTemplateProvider;
		this.filterBuilder = filterBuilder;
	}

	public List<Map<String, Object>> compute(DashboardWidgetConfig widget) {

		Criteria criteria = filterBuilder.build(widget);
		log.info(ReportsConstants.LOG_DASHBOARD_FINAL_CRITERIA, criteria.getCriteriaObject());

		String groupBy = widget.getGroupByField();
		AggregationType aggType = widget.getAggregationType();
		String aggField = widget.getAggregationField();

		GroupOperation groupOp;

		switch (aggType) {
		case COUNT -> groupOp = (groupBy != null) ? Aggregation.group(groupBy).count().as("value")
				: Aggregation.group().count().as("value");

		case SUM -> groupOp = Aggregation.group(groupBy).sum(aggField).as("value");

		case AVG -> groupOp = Aggregation.group(groupBy).avg(aggField).as("value");

		default -> throw new IllegalArgumentException(ReportsConstants.ERR_UNSUPPORTED_AGG_PREFIX + aggType);
		}

		Aggregation aggregation = Aggregation.newAggregation(Aggregation.match(criteria), groupOp,
				Aggregation.project("value").and("_id").as("label"));

		@SuppressWarnings("unchecked")
		List<Map<String, Object>> results = (List<Map<String, Object>>) (List<?>) requireMongoTemplate()
				.aggregate(aggregation, widget.getSourceCollection(), Map.class).getMappedResults();

		return results;
	}

	/** Dashboards aggregate over MongoDB collections, so they need MongoDB persistence. */
	private MongoTemplate requireMongoTemplate() {
		MongoTemplate template = mongoTemplateProvider.getIfAvailable();
		if (template == null) {
			throw new IllegalStateException("Dashboard widgets need MongoDB (railcab.reports.persistence.type=mongo)");
		}
		return template;
	}
}
