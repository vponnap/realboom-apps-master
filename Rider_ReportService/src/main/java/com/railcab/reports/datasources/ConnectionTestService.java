package com.railcab.reports.datasources;

import com.railcab.reports.generation.storage.file.model.FileStorageInfo;
import com.railcab.reports.notification.model.MailConfig;

/**
 * Service interface responsible for testing external system connectivity such
 * as SFTP servers and SMTP mail servers.
 * <p>
 * Implementations of this interface should perform non-destructive, lightweight
 * validation to ensure that the provided configuration details are valid and
 * reachable.
 * </p>
 *
 * <p>
 * Typical use cases:
 * </p>
 * <ul>
 * <li>Validating storage connectivity during configuration setup</li>
 * <li>Testing SFTP paths or user credentials before saving metadata</li>
 * <li>Checking SMTP authentication, host reachability, and port validity</li>
 * </ul>
 *
 * The input {@link FileStorageInfo} is expected to contain the credentials,
 * host details, and protocol-specific settings required for the connection.
 */
public interface ConnectionTestService {

	/**
	 * Tests SFTP server connectivity using the configuration provided in
	 * {@link FileStorageInfo}. The method should validate:
	 * <ul>
	 * <li>Host reachability</li>
	 * <li>Port accessibility</li>
	 * <li>User authentication (username/password or key-based)</li>
	 * <li>Optional: ability to list or read from the configured path</li>
	 * </ul>
	 *
	 * @param info the SFTP connection configuration
	 * @return {@code true} if the connection test succeeds, {@code false} otherwise
	 */
	boolean testSftpConnection(FileStorageInfo info);

	/**
	 * Tests SMTP server connectivity using the configuration provided in
	 * {@link FileStorageInfo}. The method should validate:
	 * <ul>
	 * <li>SMTP host and port reachability</li>
	 * <li>Authentication using username and password</li>
	 * <li>Optional: TLS/SSL handshake success</li>
	 * </ul>
	 *
	 * @param info the SMTP connection configuration
	 * @return {@code true} if SMTP connectivity is successful, {@code false}
	 *         otherwise
	 */
	boolean testSmtpConnection(MailConfig info);
}
