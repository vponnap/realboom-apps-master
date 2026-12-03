package com.railcab.reports.datasources;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.railcab.reports.generation.storage.file.model.FileStorageInfo;
import com.railcab.reports.notification.model.MailConfig;

class ConnectionTestServiceImplTest {

    private final ConnectionTestServiceImpl service = new ConnectionTestServiceImpl();
    private ServerSocket smtp;
    private Thread acceptor;

    @BeforeEach
    void startFakeSmtpServer() throws IOException {
        smtp = new ServerSocket(0, 5, InetAddress.getLoopbackAddress());
        acceptor = new Thread(() -> {
            while (!smtp.isClosed()) {
                try (Socket socket = smtp.accept();
                        BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
                        PrintWriter out = new PrintWriter(socket.getOutputStream(), true)) {
                    out.print("220 fake ESMTP\r\n");
                    out.flush();
                    String line;
                    while ((line = in.readLine()) != null) {
                        String command = line.toUpperCase();
                        if (command.startsWith("EHLO") || command.startsWith("HELO")) {
                            out.print("250 fake\r\n");
                        } else if (command.startsWith("QUIT")) {
                            out.print("221 bye\r\n");
                            out.flush();
                            break;
                        } else {
                            out.print("250 ok\r\n");
                        }
                        out.flush();
                    }
                } catch (IOException closed) {
                    // server closed or client went away
                }
            }
        }, "fake-smtp");
        acceptor.setDaemon(true);
        acceptor.start();
    }

    @AfterEach
    void stopFakeSmtpServer() throws IOException {
        smtp.close();
    }

    private static int unusedPort() throws IOException {
        try (ServerSocket socket = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            return socket.getLocalPort();
        }
    }

    private static MailConfig mail(String host, int port) {
        MailConfig config = new MailConfig();
        config.setHost(host);
        config.setPort(port);
        return config;
    }

    @Test
    void smtpServersThatAnswerAreReportedReachable() {
        assertThat(service.testSmtpConnection(mail("127.0.0.1", smtp.getLocalPort()))).isTrue();
    }

    @Test
    void smtpFailuresAndIncompleteConfigurationsAreReportedUnreachable() throws IOException {
        assertThat(service.testSmtpConnection(null)).isFalse();
        assertThat(service.testSmtpConnection(mail(" ", 25))).isFalse();
        assertThat(service.testSmtpConnection(mail("127.0.0.1", 0))).isFalse();
        assertThat(service.testSmtpConnection(mail("127.0.0.1", unusedPort()))).isFalse();

        MailConfig authenticated = mail("127.0.0.1", unusedPort());
        authenticated.setAuth(true);
        authenticated.setUsername("u");
        authenticated.setPassword("p");
        assertThat(service.testSmtpConnection(authenticated)).isFalse();
    }

    @Test
    void sftpTestsNeedAHostAndUserAndFailCleanlyWhenUnreachable() throws IOException {
        FileStorageInfo info = new FileStorageInfo();
        assertThat(service.testSftpConnection(null)).isFalse();
        assertThat(service.testSftpConnection(info)).isFalse();
        info.setSftpHost("127.0.0.1");
        assertThat(service.testSftpConnection(info)).isFalse();

        info.setSftpUser("user");
        info.setSftpPort(unusedPort());
        info.setSftpPassword("pw");
        info.setRemoteDir("/in");
        assertThat(service.testSftpConnection(info)).isFalse();
        info.setSftpPort(0);
        info.setSftpPassword(null);
        assertThat(service.testSftpConnection(info)).isFalse();
    }
}
