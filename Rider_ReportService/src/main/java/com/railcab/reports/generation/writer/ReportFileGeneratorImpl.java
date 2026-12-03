package com.railcab.reports.generation.writer;

import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.DoubleAdder;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.railcab.reports.constants.EnumHelper.CloudVendorEnum;
import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.constants.EnumHelper.StorageCategoryEnum;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.generation.metadata.repository.ReportsMetadataRepository;
import com.railcab.reports.generation.dto.InMemoryReportResult;
import com.railcab.reports.generation.dto.ReportExecutionResult;
import com.railcab.reports.generation.metadata.model.ReportsMetadata;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.generation.storage.file.model.FileStorageInfo;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.datasources.mongo.cursor.MultiCollectionMongoIterator;
import com.railcab.reports.generation.writer.ReportFileGenerator;
import com.railcab.reports.generation.metadata.ReportMetadataService;
import com.railcab.reports.generation.reportformats.ReportFormatWriterStrategy;
import com.railcab.reports.generation.storage.s3.S3Service;
import com.railcab.reports.util.report.ReportEtaEstimator;
import com.railcab.reports.util.report.ReportIteratorBuilder;
import com.railcab.reports.util.report.ReportRowLimitResolver;
import com.railcab.reports.util.report.UnifiedDataIterator;

import lombok.extern.slf4j.Slf4j;

/**
 * Streams report generation to storage and builds in-memory previews.
 */
@Service
@Slf4j
public class ReportFileGeneratorImpl implements ReportFileGenerator {

	private final S3Service s3Service;
	private final ReportsMetadataRepository reportsMetadataRepository;
	private final ReportIteratorBuilder iteratorBuilder;
	private final ReportEtaEstimator etaEstimator;
	private final ReportMetadataService metadataService;
	private final Map<ReportFormatEnum, ReportFormatWriterStrategy> formatWriters;

	public ReportFileGeneratorImpl(S3Service s3Service, ReportsMetadataRepository reportsMetadataRepository,
			ReportIteratorBuilder iteratorBuilder, ReportEtaEstimator etaEstimator,
			ReportMetadataService metadataService, List<ReportFormatWriterStrategy> formatWriters) {
		this.s3Service = s3Service;
		this.reportsMetadataRepository = reportsMetadataRepository;
		this.iteratorBuilder = iteratorBuilder;
		this.etaEstimator = etaEstimator;
		this.metadataService = metadataService;
		this.formatWriters = formatWriters.stream()
				.collect(Collectors.toMap(ReportFormatWriterStrategy::format, Function.identity()));
	}

	/**
	 * Streams report generation to storage and returns execution details.
	 */
	@Override
	public ReportExecutionResult generateReportSync(UnifiedDataIterator dataSource, SystemConfiguration config,
			ReportSpec spec, String filename, ReportsMetadata metadata, String productName) throws Exception {
		return generateReportChunkSync(dataSource, config, spec, filename, metadata, productName, Long.MAX_VALUE, true);
	}

	@Override
	public ReportExecutionResult generateReportChunkSync(UnifiedDataIterator dataSource, SystemConfiguration config,
			ReportSpec spec, String filename, ReportsMetadata metadata, String productName, long maxRecords,
			boolean closeDataSource) throws Exception {
		java.time.Instant start = java.time.Instant.now();
		AtomicLong recordCount = new AtomicLong(0);
		DoubleAdder totalAmount = new DoubleAdder();
		AtomicReference<String> chunkDataStartDate = new AtomicReference<>();
		AtomicReference<String> chunkDataEndDate = new AtomicReference<>();
		//String aesKey = config.getAesKey();
//		if (aesKey == null || aesKey.isBlank()) {
//			throw new IllegalStateException(ReportsConstants.ERR_AES_MISSING_REPORT_GEN);
//		}
		String aesKey = config.getAesKey();
		boolean encryptionEnabled = aesKey != null && !aesKey.isBlank();
		applyXlsxSheetLimit(spec, config);

		if (!encryptionEnabled) {
			log.warn("AES key missing â†’ generating preview WITHOUT encryption");
		}
		Iterator<Map<String, Object>> baseIterator;
		if (dataSource.isMulti()) {
			baseIterator = new MultiCollectionMongoIterator(dataSource.getMultiCursors(), spec);
		} else {
			baseIterator = iteratorBuilder.buildUnifiedIterator(dataSource);
		}
		Iterator<Map<String, Object>> iterator = new Iterator<>() {
			private long lastEtaUpdate = System.currentTimeMillis();

			public boolean hasNext() {
				metadataService.checkCancellation(metadata);
				return recordCount.get() < maxRecords && baseIterator.hasNext();
			}

			public Map<String, Object> next() {
				metadataService.checkCancellation(metadata);
				if (recordCount.get() >= maxRecords) {
					throw new java.util.NoSuchElementException("Chunk row limit reached");
				}
				Map<String, Object> row = baseIterator.next();
				String rowDate = resolveRowDate(row, spec);
				if (rowDate != null) {
					chunkDataStartDate.compareAndSet(null, rowDate);
					chunkDataEndDate.set(rowDate);
				}
				// SAFE AMOUNT CALCULATION
				Object amtObj = row.get(spec.getAmountFieldName()); // d004
				if (amtObj != null) {
					double amount = 0;
					if (amtObj instanceof Number) {
						amount = ((Number) amtObj).doubleValue();
					} else if (amtObj instanceof String) {
						String val = ((String) amtObj).replaceAll("[^0-9.]", "");
						if (!val.isEmpty()) {
							amount = Double.parseDouble(val);
						}
					}
					totalAmount.add(amount);
				}
				long processed = recordCount.incrementAndGet();
				metadata.setRecordsProcessed(processed);
				// RESTORE ETA / TPS UPDATE (important)
				long now = System.currentTimeMillis();
				if (processed % 10_000 == 0 || (now - lastEtaUpdate) > 5000) {
					double elapsedSec = (now - start.toEpochMilli()) / 1000.0;
					if (elapsedSec > 0) {
						metadata.setAvgTps(processed / elapsedSec);
						etaEstimator.updateEta(metadata);
						reportsMetadataRepository.update(metadata);
					}
					lastEtaUpdate = now;
				}
				return row;
			}
		};
		String reportPath;
		try {
			String s3Key = getFileStorageInfo(config.getFileStorageInfo()).getBucketPath();
			if (!s3Key.endsWith(ReportsConstants.PATH_SEPARATOR)) {
				s3Key += ReportsConstants.PATH_SEPARATOR;
			}
			s3Key += filename;
			// s3Url = s3Service.uploadStreamingToS3(productName, getFileStorageInfo(config.getFileStorageInfo()), s3Key,
			// 		os -> {
			// 			switch (spec.getReportFormat()) {
			// 				case CSV -> CsvWriterUtil.writeCsv(iterator, os, aesKey, spec, filename);
			// 				case XLSX -> XLSXGenerator.writeXlsx(null, iterator, os, spec, aesKey);
			// 				case PDF -> PdfGenerator.writePdf(null, iterator, os, spec, aesKey);
			// 			}
			// 		});
			reportPath = s3Service.uploadStreamingToS3Multipart(productName, getFileStorageInfo(config.getFileStorageInfo()), s3Key,
					os -> {
						writeByFormat(spec.getReportFormat(), iterator, os, spec, aesKey, filename);
					});
		} catch (Exception e) {
			log.error(ReportsConstants.LOG_REPORT_GENERATION_FAILED, filename, spec.getReportFormat(),
					recordCount.get(), e);
			throw e;
		} finally {
			if (closeDataSource) {
				dataSource.close();
			}
		}
		long durationMs = java.time.Duration.between(start, java.time.Instant.now()).toMillis();
		double tps = durationMs > 0 ? (recordCount.get() * 1000.0) / durationMs : recordCount.get();
		log.info(ReportsConstants.LOG_REPORT_TPS, filename, spec.getReportFormat(), recordCount.get(), durationMs,
				String.format(ReportsConstants.FORMAT_TPS_TWO_DECIMALS, tps));
		ReportExecutionResult result = new ReportExecutionResult(reportPath,spec, -1L, recordCount.get(), durationMs, tps, totalAmount.sum(),
				recordCount.get(),
				metadata.getEtaTimestamp());
		result.setChunkDataStartDate(chunkDataStartDate.get());
		result.setChunkDataEndDate(chunkDataEndDate.get());
		return result;
	}

	private String resolveRowDate(Map<String, Object> row, ReportSpec spec) {
		Object value = null;
		if (spec.getDateFieldName() != null) {
			value = row.get(spec.getDateFieldName());
		}
		if (value == null && spec.getBaseDateFieldName() != null) {
			value = row.get(spec.getBaseDateFieldName());
		}
		if (value == null && spec.getMultiCollectionDateFieldName() != null) {
			for (String fieldName : spec.getMultiCollectionDateFieldName().values()) {
				value = row.get(fieldName);
				if (value != null) {
					break;
				}
			}
		}
		return sanitizeDateForFileName(value);
	}

	private String sanitizeDateForFileName(Object value) {
		if (value == null) {
			return null;
		}
		if (value instanceof LocalDate localDate) {
			return localDate.toString();
		}
		if (value instanceof LocalDateTime localDateTime) {
			return localDateTime.toLocalDate().toString();
		}
		if (value instanceof java.time.Instant instant) {
			return DateTimeFormatter.ISO_LOCAL_DATE.withZone(java.time.ZoneOffset.UTC).format(instant);
		}
		if (value instanceof OffsetDateTime offsetDateTime) {
			return offsetDateTime.toLocalDate().toString();
		}
		if (value instanceof ZonedDateTime zonedDateTime) {
			return zonedDateTime.toLocalDate().toString();
		}
		String text = value.toString();
		if (text.length() >= 10 && text.charAt(4) == '-' && text.charAt(7) == '-') {
			text = text.substring(0, 10);
		}
		return text.replaceAll("[^A-Za-z0-9_-]", "_");
	}

	/**
	 * Generates an in-memory preview of the report.
	 */

	@Override
	public InMemoryReportResult generatePreviewReportInMemory(
			UnifiedDataIterator dataSource,
			SystemConfiguration config,
			ReportSpec spec,
			String filename,
			ReportsMetadata metadata) throws Exception {

		java.time.Instant start = java.time.Instant.now();
		AtomicLong recordCount = new AtomicLong(0);


		String aesKey = config.getAesKey();
		boolean encryptionEnabled = aesKey != null && !aesKey.isBlank();
		applyXlsxSheetLimit(spec, config);

		if (!encryptionEnabled) {
			log.warn("AES key missing â†’ generating preview WITHOUT encryption");
		}

		Iterator<Map<String, Object>> baseIterator;
		if (dataSource.isMulti()) {
			baseIterator = new MultiCollectionMongoIterator(dataSource.getMultiCursors(), spec);
		} else {
			baseIterator = iteratorBuilder.buildUnifiedIterator(dataSource);
		}

		Iterator<Map<String, Object>> iterator = new Iterator<>() {
			private long lastEtaUpdate = System.currentTimeMillis();

			@Override
			public boolean hasNext() {
				metadataService.checkCancellation(metadata);
				if (recordCount.get() >= ReportsConstants.PREVIEW_LIMIT) {
					return false;
				}
				return baseIterator.hasNext();
			}

			@Override
			public Map<String, Object> next() {
				metadataService.checkCancellation(metadata);
				if (recordCount.get() >= ReportsConstants.PREVIEW_LIMIT) {
					throw new java.util.NoSuchElementException(ReportsConstants.ERR_PREVIEW_LIMIT_REACHED);
				}

				Map<String, Object> row = baseIterator.next();
				long processed = recordCount.incrementAndGet();
				metadata.setRecordsProcessed(processed);

				long now = System.currentTimeMillis();
				if (processed % 10_000 == 0 || (now - lastEtaUpdate) > 5000) {
					double elapsedSec = (now - start.toEpochMilli()) / 1000.0;
					if (elapsedSec > 0) {
						metadata.setAvgTps(processed / elapsedSec);
						etaEstimator.updateEta(metadata);
					}
					lastEtaUpdate = now;
				}

				return row;
			}
		};

		byte[] fileBytes;

		try (ByteArrayOutputStream baos = new ByteArrayOutputStream(1024 * 1024)) {

			writeByFormat(spec.getReportFormat(), iterator, baos, spec, encryptionEnabled ? aesKey : null, filename);

			fileBytes = baos.toByteArray();

		} catch (Exception e) {
			log.error(ReportsConstants.LOG_PREVIEW_GENERATION_FAILED,
					filename,
					spec.getReportFormat(),
					recordCount.get(),
					e);
			throw e;

		} finally {
			dataSource.close();
		}

		long durationMs = java.time.Duration.between(start, java.time.Instant.now()).toMillis();
		double tps = durationMs > 0 ? (recordCount.get() * 1000.0) / durationMs : recordCount.get();

		log.info(ReportsConstants.LOG_PREVIEW_TPS,
				filename,
				spec.getReportFormat(),
				recordCount.get(),
				durationMs,
				String.format(ReportsConstants.FORMAT_TPS_TWO_DECIMALS, tps));

		return new InMemoryReportResult(
				filename,
				spec.getReportFormat(),
				fileBytes,
				recordCount.get(),
				durationMs,
				tps
		);
	}

	/**
	 * Resolves the configured S3 storage target.
	 */
	private FileStorageInfo getFileStorageInfo(List<FileStorageInfo> fileconf) {
		return fileconf.stream().filter(Objects::nonNull).filter(i -> i.getProvider() == StorageCategoryEnum.CLOUD)
				.filter(i -> i.getCloudVendorProvider() == CloudVendorEnum.AWS_S3).findFirst().orElse(null);
	}

	private void writeByFormat(ReportFormatEnum format,
			Iterator<Map<String, Object>> iterator,
			OutputStream outputStream,
			ReportSpec spec,
			String aesKey,
			String filename) {
		ReportFormatWriterStrategy strategy = formatWriters.get(format);
		if (strategy == null) {
			throw new IllegalArgumentException("Unsupported report format: " + format);
		}
		strategy.write(iterator, outputStream, spec, aesKey, filename);
	}

	private void applyXlsxSheetLimit(ReportSpec spec, SystemConfiguration config) {
		if (spec != null && spec.getReportFormat() == ReportFormatEnum.XLSX) {
			ReportRowLimitResolver.applyResolvedXlsxSheetRowLimit(spec, config);
		}
	}
}
