package com.railcab.reports.generation.data;

import com.railcab.reports.dto.CommonResponseObject;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;

import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.constants.EnumHelper.DatabaseProvidersEnum;
import com.railcab.reports.datasources.factory.DataSourceFactory;
import com.railcab.reports.datasources.factory.UnifiedDataSourceClient;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.generation.data.ReportDataService;
import com.railcab.reports.util.report.UnifiedDataIterator;

import lombok.extern.slf4j.Slf4j;

/**
 * Resolves the data source client and fetches report data.
 */
@Service
@Lazy
@Slf4j
public class ReportDataServiceImpl implements ReportDataService {

	private final DataSourceFactory reportDatabaseFactory;

	public ReportDataServiceImpl(DataSourceFactory reportDatabaseFactory) {
		this.reportDatabaseFactory = reportDatabaseFactory;
	}

	/**
	 * Fetches data for the given report spec.
	 */
	@Override
	public UnifiedDataIterator fetchReportData(SystemConfiguration config, ReportSpec spec,String merchantId) {
		DatabaseProvidersEnum dbType = config.getDatabaseProvider();
		log.info(ReportsConstants.LOG_FETCH_REPORT_DATA, dbType, spec.getOutputFileName());
		UnifiedDataSourceClient database = reportDatabaseFactory.resolve(dbType);
		return database.fetchData(config, spec,merchantId);
	}

	@Override
	public CommonResponseObject retrieveRowCount(SystemConfiguration config, ReportSpec spec, String merchantId) {
		DatabaseProvidersEnum dbType = config.getDatabaseProvider();
		log.info("Row count retrieval started. DB Type: {}, Report: {}", dbType, spec.getOutputFileName());
		UnifiedDataSourceClient database = reportDatabaseFactory.resolve(dbType);
		CommonResponseObject response = database.retrieveRowCount(config, spec, merchantId);
		log.info("Row count retrieval result: success={}, message={}", response.isSuccess(), response.getMessage());
		return response;
	}

	@Override
	public CommonResponseObject rowDataValidation(SystemConfiguration config, ReportSpec spec, String merchantId) {

		DatabaseProvidersEnum dbType = config.getDatabaseProvider();
		log.info("Row data validation started. DB Type: {}, Report: {}", dbType, spec.getOutputFileName());

		UnifiedDataSourceClient database = reportDatabaseFactory.resolve(dbType);

		CommonResponseObject response = database.rowDataValidation(config, spec,merchantId);

		log.info("Row validation result: success={}, message={}", response.isSuccess(), response.getMessage());

		return response;
	}

}
