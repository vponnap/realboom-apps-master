package com.railcab.reports.datasources;

import com.railcab.reports.constants.ReportsConstants;
import java.util.Properties;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.jcraft.jsch.ChannelSftp;
import com.jcraft.jsch.JSch;
import com.jcraft.jsch.Session;
import com.railcab.reports.generation.storage.file.model.FileStorageInfo;
import com.railcab.reports.notification.model.MailConfig;

import jakarta.mail.Transport;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
public class ConnectionTestServiceImpl implements ConnectionTestService {

	private static final int DEFAULT_SFTP_PORT = 22;
	private static final int DEFAULT_TIMEOUT_MS = 10_000;

	@Override
	public boolean testSftpConnection(FileStorageInfo info) {
		if (info == null || !StringUtils.hasText(info.getSftpHost()) || !StringUtils.hasText(info.getSftpUser())) {
			return false;
		}

		Session session = null;
		ChannelSftp channel = null;
		try {
			int port = info.getSftpPort() > 0 ? info.getSftpPort() : DEFAULT_SFTP_PORT;
			JSch jsch = new JSch();
			session = jsch.getSession(info.getSftpUser(), info.getSftpHost(), port);
			if (StringUtils.hasText(info.getSftpPassword())) {
				session.setPassword(info.getSftpPassword());
			}
			Properties config = new Properties();
			config.put(ReportsConstants.SSH_STRICT_HOST_KEY_CHECKING, ReportsConstants.SSH_STRICT_HOST_KEY_NO);
			session.setConfig(config);
			session.connect(DEFAULT_TIMEOUT_MS);

			channel = (ChannelSftp) session.openChannel("sftp");
			channel.connect(DEFAULT_TIMEOUT_MS);
			if (StringUtils.hasText(info.getRemoteDir())) {
				channel.cd(info.getRemoteDir());
			}
			return true;
		} catch (Exception ex) {
			log.warn("SFTP connection test failed | host={} | user={}", info.getSftpHost(), info.getSftpUser(), ex);
			return false;
		} finally {
			if (channel != null && channel.isConnected()) {
				channel.disconnect();
			}
			if (session != null && session.isConnected()) {
				session.disconnect();
			}
		}
	}

	@Override
	public boolean testSmtpConnection(MailConfig info) {
		if (info == null || !StringUtils.hasText(info.getHost()) || info.getPort() <= 0) {
			return false;
		}

		Properties props = new Properties();
		props.put(ReportsConstants.SMTP_HOST, info.getHost());
		props.put(ReportsConstants.SMTP_PORT, String.valueOf(info.getPort()));
		props.put(ReportsConstants.SMTP_AUTH, String.valueOf(info.isAuth()));
		props.put(ReportsConstants.SMTP_STARTTLS_ENABLE, String.valueOf(info.isStartTls()));
		props.put(ReportsConstants.SMTP_SSL_ENABLE, String.valueOf(info.isSsl()));
		props.put(ReportsConstants.SMTP_CONNECTION_TIMEOUT, String.valueOf(DEFAULT_TIMEOUT_MS));
		props.put(ReportsConstants.SMTP_TIMEOUT, String.valueOf(DEFAULT_TIMEOUT_MS));
		props.put(ReportsConstants.SMTP_WRITE_TIMEOUT, String.valueOf(DEFAULT_TIMEOUT_MS));

		jakarta.mail.Session session = jakarta.mail.Session.getInstance(props);
		try (Transport transport = session.getTransport("smtp")) {
			if (info.isAuth()) {
				transport.connect(info.getHost(), info.getPort(), info.getUsername(), info.getPassword());
			} else {
				transport.connect(info.getHost(), info.getPort(), null, null);
			}
			return true;
		} catch (Exception ex) {
			log.warn("SMTP connection test failed | host={} | port={}", info.getHost(), info.getPort(), ex);
			return false;
		}
	}
}
