package com.railcab.reports.generation.storage.s3;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

import org.springframework.web.multipart.MultipartFile;

import com.amazonaws.services.s3.AmazonS3;
import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.generation.storage.file.model.FileUploadMetadata;
import com.railcab.reports.generation.storage.file.model.FileStorageInfo;

/**
 * Service interface for handling AWS S3 file storage operations used by the
 * reporting engine. Supports asynchronous file uploads and synchronous file
 * retrieval based on product-specific storage configurations.
 *
 * <p>
 * This service is responsible for:
 * </p>
 * <ul>
 * <li>Uploading generated reports (PDF/XLSX) to S3 asynchronously</li>
 * <li>Selecting correct S3 storage configuration based on product</li>
 * <li>Returning download-ready streams for stored files</li>
 * <li>Executing uploads on a user-supplied asynchronous executor</li>
 * </ul>
 */
public interface S3Service {

	/**
	 * Uploads a file to AWS S3 asynchronously.
	 *
	 * <p>
	 * The file content is provided as a {@link CompletableFuture}, which allows the
	 * calling process (typically the report generation engine) to start the upload
	 * once the file is fully generated. File storage configuration is determined
	 * based on the provided product name.
	 * </p>
	 *
	 * @param fileName    the name under which the file should be stored in S3.
	 * @param fileFuture  a future that resolves to the byte[] file content.
	 * @param productName the product or module name used to determine S3 bucket
	 *                    configuration.
	 * @param fileconf    list of file-storage configurations for all
	 *                    products/modules.
	 * @param taskExecx   executor for running the asynchronous upload task.
	 *
	 * @return a {@link CompletableFuture} containing the S3 file path or URL after
	 *         upload completes.
	 */
	CompletableFuture<String> uploadFileAsync(String fileName, CompletableFuture<byte[]> fileFuture, String productName,
			List<FileStorageInfo> fileconf, Executor taskExecx);

	CompletableFuture<String> uploadStreamAsync(String fileName, InputStream inputStream, long fileSize,
                                                String productName, List<FileStorageInfo> fileConf, Executor taskExecx);

	/**
	 * Retrieves a file stored in AWS S3 and returns it as a
	 * {@link ByteArrayOutputStream}.
	 *
	 * <p>
	 * This is a synchronous operation typically used when generating preview
	 * downloads or when reports need to be returned directly to the caller.
	 * </p>
	 *
	 * @param filePath    the path or key of the file in S3.
	 * @param productName the product or module name used to determine S3 bucket
	 *                    configuration.
	 * @param fileconf    list of file-storage configurations for all
	 *                    products/modules.
	 *
	 * @return a {@link ByteArrayOutputStream} containing the downloaded file.
	 * @throws IOException if the request to S3 fails or file cannot be read.
	 */
	ByteArrayOutputStream getByFileName(String filePath, String productName, List<FileStorageInfo> fileconf)
			throws IOException;

	String uploadStreamingToS3(String productName, FileStorageInfo bucket, String key,
                               Consumer<OutputStream> writer);

	byte[] downloadAsBytes(String s3Path, String productName, List<FileStorageInfo> fileConf) throws IOException;

	InputStream getInputStream(String s3Path, String productName, List<FileStorageInfo> fileConf);

	InputStream getObjectStream(String s3Path, String productName, List<FileStorageInfo> fileConf);

	String extractS3Key(String bucketName, String url);

	String generatePresignedUrl(String productName, String key,
                                List<FileStorageInfo> fileconf);

	AmazonS3 getOrCreateS3Client(String productName, FileStorageInfo cfg);

	FileUploadMetadata storeMultipartFiletoS3(CommonRequestObject request, MultipartFile file, String bucketName,
                                              String bucketPath, String region, String accessKey, String secretKey);
	
	String extractObjectKeyFromS3Url(String filePath);
	
	MultipartFile loadMultipartFileFromS3(String bucketName, String objectKey, String region, String accessKey,
                                          String secretKey);

	/**
	 * Fetch S3 object size (in bytes) using filename / key / full S3 URL
	 * Uses HEAD request (no download)
	 */
    long getS3FileSize(String s3Path, String productName, List<FileStorageInfo> fileConf);

	String uploadStreamingToS3Multipart(String productName, FileStorageInfo fileStorageInfo, String key, Consumer<OutputStream> writer);

}
