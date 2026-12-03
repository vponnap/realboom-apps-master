package com.railcab.reports.datasources.factory;

import com.railcab.reports.constants.EnumHelper.DatabaseProvidersEnum;
import com.railcab.reports.constants.EnumHelper.OperationsEnum;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.datasources.model.DatabaseConfig;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.util.report.UnifiedDataIterator;

public interface UnifiedDataSourceClient {

	DatabaseProvidersEnum type();

	CommonResponseObject rowDataValidation(SystemConfiguration config, ReportSpec spec,String merchantId);

	CommonResponseObject retrieveRowCount(SystemConfiguration config, ReportSpec spec,String merchantId);

	UnifiedDataIterator fetchData(SystemConfiguration config, ReportSpec spec,String merchantId);

	CommonResponseObject fetchCollectionsData(DatabaseConfig databaseConfig, OperationsEnum operation);

	CommonResponseObject fetchFieldsData(DatabaseConfig databaseConfig, OperationsEnum operation, String CollectionName);

	CommonResponseObject TestData(DatabaseConfig databaseConfig, OperationsEnum operation, ReportSpec spec,String merchantId);
}
