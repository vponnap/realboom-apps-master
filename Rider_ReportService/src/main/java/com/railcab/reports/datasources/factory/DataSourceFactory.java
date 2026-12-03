package com.railcab.reports.datasources.factory;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

import com.railcab.reports.constants.EnumHelper.DatabaseProvidersEnum;
import com.railcab.reports.constants.ReportsConstants;

@Component
@Lazy
public class DataSourceFactory {

	private final Map<DatabaseProvidersEnum, UnifiedDataSourceClient> registry;

	public DataSourceFactory(List<UnifiedDataSourceClient> databases) {
		this.registry = databases.stream()
				.collect(Collectors.toMap(UnifiedDataSourceClient::type, Function.identity()));
	}

	public UnifiedDataSourceClient resolve(DatabaseProvidersEnum type) {
		UnifiedDataSourceClient db = registry.get(type);
		if (db == null) {
			throw new IllegalArgumentException(ReportsConstants.ERR_UNSUPPORTED_DB_TYPE_PREFIX + type);
		}
		return db;
	}
}
