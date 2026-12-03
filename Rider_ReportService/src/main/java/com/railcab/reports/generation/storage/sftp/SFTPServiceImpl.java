package com.railcab.reports.generation.storage.sftp;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;

import org.springframework.core.io.ByteArrayResource;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.jcraft.jsch.ChannelSftp;
import com.jcraft.jsch.JSch;
import com.jcraft.jsch.JSchException;
import com.jcraft.jsch.Session;
import com.jcraft.jsch.SftpException;
import com.railcab.reports.configuration.database.ConnectionPoolManager;
import com.railcab.reports.constants.EnumHelper.StorageCategoryEnum;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.exceptions.ResourceNotFoundException;
import com.railcab.reports.generation.storage.exception.SftpDownloadException;
import com.railcab.reports.generation.storage.file.model.FileStorageInfo;
import com.railcab.reports.generation.storage.sftp.SFTPService;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import io.github.resilience4j.timelimiter.annotation.TimeLimiter;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
public class SFTPServiceImpl implements SFTPService {

	private final ConnectionPoolManager poolManager;

	public SFTPServiceImpl(ConnectionPoolManager poolManager) {
		this.poolManager = poolManager;
	}

	private JSch getOrCreateJSch(String productName) {
		String key = ReportsConstants.SFTP_POOL_KEY_PREFIX + productName;

		return poolManager.getOrCreate(key, () -> {
			log.info(ReportsConstants.LOG_SFTP_POOL_CREATE, productName);
			return new JSch();
		});
	}

	@Retry(name = ReportsConstants.RETRY_SFTP)
	@CircuitBreaker(name = ReportsConstants.CB_SFTP, fallbackMethod = "downloadFileFromSftpFallback")
	public ByteArrayResource downloadFileFromSftp(String fileName, String productName, List<FileStorageInfo> fileInfo) {
		log.info(ReportsConstants.LOG_SFTP_DOWNLOAD_START, productName, fileName);
		Session session = null;
		ChannelSftp channel = null;
		if (!StringUtils.hasText(fileName)) {
			throw new IllegalArgumentException(ReportsConstants.ERR_FILENAME_REQUIRED);
		}
		if (!StringUtils.hasText(productName)) {
			throw new IllegalArgumentException(ReportsConstants.ERR_PRODUCTNAME_REQUIRED);
		}
		FileStorageInfo storageInfo = getFileStorageInfo(fileInfo);
		if (storageInfo == null) {
			throw new ResourceNotFoundException(ReportsConstants.ERR_SFTP_STORAGE_NOT_FOUND_PREFIX + productName);
		}
		log.debug(ReportsConstants.LOG_SFTP_STORAGE_INFO, productName, storageInfo.getSftpHost(),
				storageInfo.getSftpPort(), storageInfo.getSftpUser(), storageInfo.getRemoteDir());
		try {
			JSch jsch = getOrCreateJSch(productName);
			session = jsch.getSession(storageInfo.getSftpUser(), storageInfo.getSftpHost(), storageInfo.getSftpPort());
			session.setPassword(storageInfo.getSftpPassword());
			session.setConfig(ReportsConstants.CONFIG, ReportsConstants.NO);
			session.connect(ReportsConstants.SFTP_CONNECTION_TIMEOUT_MS);
			channel = (ChannelSftp) session.openChannel(ReportsConstants.SFTP);
			channel.connect(ReportsConstants.SFTP_CONNECTION_TIMEOUT_MS);
			channel.cd(storageInfo.getRemoteDir());
			try (InputStream inputStream = channel.get(fileName);
					ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {
				byte[] buffer = new byte[ReportsConstants.SFTP_BUFFER_SIZE];
				int bytesRead;
				long totalBytes = 0;
				while ((bytesRead = inputStream.read(buffer)) != -1) {
					outputStream.write(buffer, 0, bytesRead);
					totalBytes += bytesRead;
				}
				log.info(ReportsConstants.LOG_SFTP_DOWNLOAD_SUCCESS, fileName, totalBytes);
				return new ByteArrayResource(outputStream.toByteArray());
			}

		} catch (SftpException e) {
			throw new SftpDownloadException(ReportsConstants.ERR_SFTP_ACCESS_FILE_PREFIX + fileName, e);
		} catch (JSchException e) {
			throw new SftpDownloadException(ReportsConstants.ERR_SFTP_CONNECT_PREFIX + productName, e);
		} catch (IOException e) {
			throw new SftpDownloadException(ReportsConstants.ERR_SFTP_IO_ERROR_PREFIX + fileName, e);
		} finally {
			if (channel != null && channel.isConnected())
				channel.disconnect();
			if (session != null && session.isConnected())
				session.disconnect();
		}
	}

	@CircuitBreaker(name = ReportsConstants.CB_SFTP, fallbackMethod = "uploadByteFileAsyncFallback")
	@TimeLimiter(name = ReportsConstants.TL_SFTP)
	public CompletableFuture<String> uploadByteFileAsync(String fileName, CompletableFuture<byte[]> fileFuture,
			String productName, List<FileStorageInfo> fileInfo, Executor taskExecx) {
		Objects.requireNonNull(fileFuture, ReportsConstants.ERR_FILE_FUTURE_NULL);
		Objects.requireNonNull(fileName, ReportsConstants.ERR_FILE_NAME_NULL);
		return fileFuture.thenApplyAsync(bytes -> {
			if (bytes == null || bytes.length == 0) {
				throw new CompletionException(new IllegalArgumentException(ReportsConstants.ERR_FILE_BYTES_EMPTY));
			}
			Session session = null;
			ChannelSftp channel = null;
			FileStorageInfo storageInfo = getFileStorageInfo(fileInfo);
			if (storageInfo == null) {
				throw new CompletionException(new IllegalStateException(
						ReportsConstants.ERR_SFTP_STORAGE_INFO_NOT_FOUND_PREFIX + productName));
			}
			try {
				log.info(ReportsConstants.LOG_SFTP_UPLOAD_START, fileName);
				JSch jsch = getOrCreateJSch(productName);
				session = jsch.getSession(storageInfo.getSftpUser(), storageInfo.getSftpHost(),
						storageInfo.getSftpPort());
				session.setPassword(storageInfo.getSftpPassword());
				session.setConfig(ReportsConstants.CONFIG, ReportsConstants.NO);
				session.connect(ReportsConstants.SFTP_CONNECTION_TIMEOUT_MS);
				channel = (ChannelSftp) session.openChannel(ReportsConstants.SFTP);
				channel.connect(ReportsConstants.SFTP_CONNECTION_TIMEOUT_MS);
				String remoteDir = storageInfo.getRemoteDir();
				if (!remoteDir.endsWith(ReportsConstants.PATH_SEPARATOR)) {
					remoteDir += ReportsConstants.PATH_SEPARATOR;
				}
				String remoteFilePath = remoteDir + fileName;
				channel.cd(remoteDir);
				try (ByteArrayInputStream inputStream = new ByteArrayInputStream(bytes)) {
					channel.put(inputStream, fileName);
				}
				log.info(ReportsConstants.LOG_SFTP_UPLOAD_SUCCESS, remoteFilePath);
				return remoteFilePath;
			} catch (Exception e) {
				log.error(ReportsConstants.ERR_SFTP_UPLOAD_FAILED, e);
				throw new CompletionException(e);
			} finally {
				if (channel != null && channel.isConnected())
					channel.disconnect();
				if (session != null && session.isConnected())
					session.disconnect();

				log.info(ReportsConstants.LOG_SFTP_UPLOAD_END, fileName);
			}
		}, taskExecx);
	}


	@CircuitBreaker(name = ReportsConstants.CB_SFTP, fallbackMethod = "uploadStreamAsyncFallback")
	@TimeLimiter(name = ReportsConstants.TL_SFTP)
	public CompletableFuture<String> uploadStreamAsync(String fileName, InputStream inputStream, long fileSize,
			String productName, List<FileStorageInfo> fileInfo, Executor taskExecx) {
		Objects.requireNonNull(inputStream, ReportsConstants.ERR_INPUT_STREAM_NULL);
		Objects.requireNonNull(fileName, ReportsConstants.ERR_FILE_NAME_NULL);

		return CompletableFuture.supplyAsync(() -> {
			Session session = null;
			ChannelSftp channel = null;

			FileStorageInfo storageInfo = getFileStorageInfo(fileInfo);
			if (storageInfo == null) {
				throw new IllegalStateException(ReportsConstants.ERR_SFTP_STORAGE_INFO_NOT_FOUND_PREFIX + productName);
			}

			try {
				log.info(ReportsConstants.LOG_SFTP_UPLOAD_START, fileName);

				JSch jsch = getOrCreateJSch(productName);
				session = jsch.getSession(storageInfo.getSftpUser(), storageInfo.getSftpHost(),
						storageInfo.getSftpPort());

				session.setPassword(storageInfo.getSftpPassword());
				session.setConfig(ReportsConstants.CONFIG, ReportsConstants.NO);
				session.connect(ReportsConstants.SFTP_CONNECTION_TIMEOUT_MS);

				channel = (ChannelSftp) session.openChannel(ReportsConstants.SFTP);
				channel.connect(ReportsConstants.SFTP_CONNECTION_TIMEOUT_MS);

				String remoteDir = storageInfo.getRemoteDir();
				if (!remoteDir.endsWith(ReportsConstants.PATH_SEPARATOR)) {
					remoteDir += ReportsConstants.PATH_SEPARATOR;
				}

				channel.cd(remoteDir);

				// 🔥 STREAM DIRECTLY (NO BYTE ARRAY)
				channel.put(inputStream, fileName);

				String remoteFilePath = remoteDir + fileName;
				log.info(ReportsConstants.LOG_SFTP_UPLOAD_SUCCESS, remoteFilePath);

				return remoteFilePath;

			} catch (Exception e) {
				log.error(ReportsConstants.ERR_SFTP_UPLOAD_FAILED, e);
				throw new CompletionException(e);

			} finally {
				try {
					if (channel != null && channel.isConnected()) {
						channel.disconnect();
					}
					if (session != null && session.isConnected()) {
						session.disconnect();
					}
				} catch (Exception ignored) {
				}

				log.info(ReportsConstants.LOG_SFTP_UPLOAD_END, fileName);
			}
		}, taskExecx);
	}

	public FileStorageInfo getFileStorageInfo(List<FileStorageInfo> fileInfo) {
		log.debug(ReportsConstants.LOG_SFTP_FILEINFO_FETCH, fileInfo);
		return fileInfo.stream().filter(Objects::nonNull).filter(i -> i.getProvider() == StorageCategoryEnum.SFTP)
				.findFirst().orElse(null);
	}

	private ByteArrayResource downloadFileFromSftpFallback(String fileName, String productName,
			List<FileStorageInfo> fileInfo, Throwable ex) {
		throw new SftpDownloadException("SFTP download failed via resilience fallback for file: " + fileName, ex);
	}

	private CompletableFuture<String> uploadByteFileAsyncFallback(String fileName, CompletableFuture<byte[]> fileFuture,
			String productName, List<FileStorageInfo> fileInfo, Executor taskExecx, Throwable ex) {
		return CompletableFuture.failedFuture(
				new SftpDownloadException("SFTP byte upload failed via resilience fallback for file: " + fileName, ex));
	}

	private CompletableFuture<String> uploadStreamAsyncFallback(String fileName, InputStream inputStream, long fileSize,
			String productName, List<FileStorageInfo> fileInfo, Executor taskExecx, Throwable ex) {
		return CompletableFuture.failedFuture(
				new SftpDownloadException("SFTP stream upload failed via resilience fallback for file: " + fileName, ex));
	}
}
