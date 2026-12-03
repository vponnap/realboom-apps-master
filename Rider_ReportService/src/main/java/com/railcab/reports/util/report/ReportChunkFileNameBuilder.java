package com.railcab.reports.util.report;

public final class ReportChunkFileNameBuilder {

	private ReportChunkFileNameBuilder() {
	}

	public static String buildStorageChunkFileName(String fileName, int chunkIndex, int totalChunks, long startRow,
			long endRow) {
		String suffix = "_part_" + chunkIndex + "_of_" + totalChunks + "_records_" + startRow + "_" + endRow;
		return appendSuffixBeforeExtension(fileName, suffix);
	}

	public static String buildMetadataChunkFileName(String fileName, int chunkIndex, int totalChunks,
			String dataStartDate, String dataEndDate, String fallbackFileName) {
		if (dataStartDate == null || dataEndDate == null) {
			return fallbackFileName;
		}
		String suffix = "_part_" + chunkIndex + "_of_" + totalChunks + "_" + dataStartDate + "_to_" + dataEndDate;
		return appendSuffixBeforeExtension(fileName, suffix);
	}

	private static String appendSuffixBeforeExtension(String fileName, String suffix) {
		int dotIndex = fileName.lastIndexOf('.');
		if (dotIndex <= 0) {
			return fileName + suffix;
		}
		return fileName.substring(0, dotIndex) + suffix + fileName.substring(dotIndex);
	}
}
