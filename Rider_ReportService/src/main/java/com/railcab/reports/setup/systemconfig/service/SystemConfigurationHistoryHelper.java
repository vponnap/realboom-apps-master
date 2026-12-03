package com.railcab.reports.setup.systemconfig.service;

import java.time.Instant;

import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.exceptions.ServiceOperationException;
import com.railcab.reports.setup.systemconfig.model.SystemConfigHistory;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.setup.systemconfig.repository.SystemConfigHistoryRepository;

@Component
public class SystemConfigurationHistoryHelper {

	private final SystemConfigHistoryRepository historyRepository;

	private final ObjectMapper objectMapper;

	public SystemConfigurationHistoryHelper(SystemConfigHistoryRepository historyRepository,
			ObjectMapper objectMapper) {
		this.historyRepository = historyRepository;
		this.objectMapper = objectMapper;
	}

	/**
	 * Save snapshot of SystemConfiguration as history.
	 */
	public void saveHistory(SystemConfiguration config, String reason) {
		try {
			SystemConfigHistory history = new SystemConfigHistory();
			history.setProductName(config.getProductName());
			history.setVersion(config.getVersion());
			history.setSnapshotJson(objectMapper.writeValueAsString(config));
			history.setChangedAt(Instant.now());
			history.setChangeReason(reason);
			historyRepository.save(history);
		} catch (JsonProcessingException ex) {
			throw new ServiceOperationException(ReportsConstants.ERR_SYS_CONFIG_HISTORY_SERIALIZATION_FAILED, ex);
		} catch (DataAccessException ex) {
			throw ex; // handled by GlobalExceptionHandler
		} catch (Exception ex) {
			throw new ServiceOperationException(ReportsConstants.ERR_SYS_CONFIG_HISTORY_SAVE_FAILED, ex);
		}
	}

	/**
	 * Fetch specific version from history.
	 */
	public SystemConfigHistory findHistory(String productName, int version) {
		return historyRepository.findByProductNameAndVersion(productName, version).orElse(null);
	}
}
