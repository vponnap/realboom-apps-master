package com.railcab.train.reportjob.dto;

/**
 * A finished report file ready to stream.
 *
 * @param fileName    suggested download name
 * @param contentType media type
 * @param content     the file bytes
 */
public record ReportJobDownload(String fileName, String contentType, byte[] content) {
}
