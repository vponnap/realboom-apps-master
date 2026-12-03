package com.railcab.reports.generation.storage.sftp;

import java.io.InputStream;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

import org.springframework.core.io.ByteArrayResource;

import com.railcab.reports.generation.storage.file.model.FileStorageInfo;

/**
 * Service interface for handling SFTP-based file upload and download operations
 * used by the reporting engine. This service abstracts all interactions with
 * external SFTP servers configured per product/module.
 *
 * <p>
 * Responsibilities include:
 * </p>
 * <ul>
 * <li>Downloading stored reports or templates from an SFTP server</li>
 * <li>Uploading generated files (PDF/XLSX) asynchronously to SFTP</li>
 * <li>Selecting SFTP configuration based on product name</li>
 * <li>Supporting non-blocking upload execution using custom executors</li>
 * </ul>
 */
public interface SFTPService {

	/**
	 * Downloads a file from an SFTP server and returns it as a
	 * {@link ByteArrayResource}.
	 *
	 * <p>
	 * This is typically used when a report needs to be retrieved for download,
	 * preview, or further processing.
	 * </p>
	 *
	 * @param fileName    the name of the file to download.
	 * @param productName the product/module name used to select the correct SFTP
	 *                    configuration.
	 * @param fileInfo    list of file storage configurations for different
	 *                    products/modules.
	 *
	 * @return a {@link ByteArrayResource} containing the downloaded file.
	 */
	ByteArrayResource downloadFileFromSftp(String fileName, String productName, List<FileStorageInfo> fileInfo);

	/**
	 * Uploads a file to an SFTP server asynchronously.
	 *
	 * <p>
	 * This method accepts a {@link CompletableFuture} representing the file content
	 * (byte array), allowing the file to be uploaded once fully generated. The
	 * upload runs on the supplied asynchronous {@link Executor}.
	 * </p>
	 *
	 * @param fileName    the name under which the file should be stored.
	 * @param fileFuture  a future that resolves to the byte[] file content.
	 * @param productName the product/module name for selecting SFTP configuration.
	 * @param fileInfo    list of file storage configurations used to determine
	 *                    host, port, path, etc.
	 * @param taskExecx   executor for running the async upload task.
	 *
	 * @return a {@link CompletableFuture} containing the final SFTP path or
	 *         filename.
	 */
	CompletableFuture<String> uploadByteFileAsync(String fileName, CompletableFuture<byte[]> fileFuture,
			String productName, List<FileStorageInfo> fileInfo, Executor taskExecx);
	
	
	CompletableFuture<String> uploadStreamAsync(String fileName, InputStream inputStream, long fileSize,
                                                String productName, List<FileStorageInfo> fileInfo, Executor taskExecx);

	/**
	 * Extracts the SFTP storage configuration for the given product/module from the
	 * list of all configured file storage definitions.
	 *
	 * <p>
	 * This resolves values such as host, port, username, password, and remote
	 * directory.
	 * </p>
	 *
	 * @param fileInfo list of file storage configurations.
	 *
	 * @return the {@link FileStorageInfo} matching SFTP configuration for the
	 *         product.
	 */
	FileStorageInfo getFileStorageInfo(List<FileStorageInfo> fileInfo);
}
