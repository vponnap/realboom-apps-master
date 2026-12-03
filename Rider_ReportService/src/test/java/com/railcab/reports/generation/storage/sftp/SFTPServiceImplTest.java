package com.railcab.reports.generation.storage.sftp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.function.Supplier;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;

import com.jcraft.jsch.ChannelSftp;
import com.jcraft.jsch.JSch;
import com.jcraft.jsch.JSchException;
import com.jcraft.jsch.Session;
import com.jcraft.jsch.SftpException;
import com.railcab.reports.configuration.database.ConnectionPoolManager;
import com.railcab.reports.constants.EnumHelper.StorageCategoryEnum;
import com.railcab.reports.exceptions.ResourceNotFoundException;
import com.railcab.reports.generation.storage.exception.SftpDownloadException;
import com.railcab.reports.generation.storage.file.model.FileStorageInfo;

class SFTPServiceImplTest {

    private static final Executor DIRECT = Runnable::run;

    private ConnectionPoolManager pool;
    private JSch jsch;
    private Session session;
    private ChannelSftp channel;
    private SFTPServiceImpl service;
    private FileStorageInfo info;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() throws Exception {
        pool = mock(ConnectionPoolManager.class);
        jsch = mock(JSch.class);
        session = mock(Session.class);
        channel = mock(ChannelSftp.class);
        service = new SFTPServiceImpl(pool);
        when(pool.getOrCreate(anyString(), any(Supplier.class))).thenAnswer(i -> {
            ((Supplier<Object>) i.getArgument(1)).get();
            return jsch;
        });
        when(jsch.getSession(anyString(), anyString(), anyInt())).thenReturn(session);
        when(session.openChannel(anyString())).thenReturn(channel);
        when(session.isConnected()).thenReturn(true);
        when(channel.isConnected()).thenReturn(true);
        info = new FileStorageInfo();
        info.setProvider(StorageCategoryEnum.SFTP);
        info.setSftpHost("host");
        info.setSftpPort(22);
        info.setSftpUser("user");
        info.setSftpPassword("pw");
        info.setRemoteDir("/in");
    }

    @Test
    void downloadReturnsTheRemoteFileContent() throws Exception {
        when(channel.get("report.csv")).thenReturn(new ByteArrayInputStream("a,b".getBytes()));

        ByteArrayResource resource = service.downloadFileFromSftp("report.csv", "RIDES", List.of(info));

        assertThat(resource.getByteArray()).isEqualTo("a,b".getBytes());
        verify(channel).cd("/in");
        verify(channel).disconnect();
        verify(session).disconnect();
    }

    @Test
    void downloadValidatesItsInputs() {
        assertThatThrownBy(() -> service.downloadFileFromSftp(" ", "RIDES", List.of(info)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.downloadFileFromSftp("f", " ", List.of(info)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.downloadFileFromSftp("f", "RIDES", List.of()))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void downloadFailuresAreTranslated() throws Exception {
        when(channel.get("missing.csv")).thenThrow(new SftpException(2, "no such file"));
        assertThatThrownBy(() -> service.downloadFileFromSftp("missing.csv", "RIDES", List.of(info)))
                .isInstanceOf(SftpDownloadException.class);

        InputStream broken = mock(InputStream.class);
        when(broken.read(any(byte[].class))).thenThrow(new java.io.IOException("reset"));
        when(channel.get("broken.csv")).thenReturn(broken);
        assertThatThrownBy(() -> service.downloadFileFromSftp("broken.csv", "RIDES", List.of(info)))
                .isInstanceOf(SftpDownloadException.class);

        doThrow(new JSchException("auth fail")).when(session).connect(anyInt());
        assertThatThrownBy(() -> service.downloadFileFromSftp("f.csv", "RIDES", List.of(info)))
                .isInstanceOf(SftpDownloadException.class);
    }

    @Test
    void byteUploadsWriteIntoTheRemoteDirectory() throws Exception {
        String path = service.uploadByteFileAsync("out.csv", CompletableFuture.completedFuture("x".getBytes()), "RIDES",
                List.of(info), DIRECT).get();

        assertThat(path).isEqualTo("/in/out.csv");
        verify(channel).put(any(InputStream.class), eq("out.csv"));

        info.setRemoteDir("/slash/");
        assertThat(service.uploadByteFileAsync("o.csv", CompletableFuture.completedFuture("x".getBytes()), "RIDES",
                List.of(info), DIRECT).get()).isEqualTo("/slash/o.csv");
    }

    @Test
    void byteUploadsRejectEmptyContentMissingStorageAndPropagateTransportErrors() throws Exception {
        assertThatThrownBy(() -> service.uploadByteFileAsync(null, CompletableFuture.completedFuture(new byte[1]), "P",
                List.of(info), DIRECT)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.uploadByteFileAsync("f", null, "P", List.of(info), DIRECT))
                .isInstanceOf(NullPointerException.class);

        CompletableFuture<String> empty = service.uploadByteFileAsync("f", CompletableFuture.completedFuture(new byte[0]),
                "P", List.of(info), DIRECT);
        assertThatThrownBy(empty::join).isInstanceOf(CompletionException.class)
                .hasRootCauseInstanceOf(IllegalArgumentException.class);
        CompletableFuture<String> noStorage = service.uploadByteFileAsync("f",
                CompletableFuture.completedFuture(new byte[1]), "P", List.of(), DIRECT);
        assertThatThrownBy(noStorage::join).hasRootCauseInstanceOf(IllegalStateException.class);

        doThrow(new JSchException("down")).when(session).connect(anyInt());
        CompletableFuture<String> failing = service.uploadByteFileAsync("f",
                CompletableFuture.completedFuture(new byte[1]), "P", List.of(info), DIRECT);
        assertThatThrownBy(failing::join).hasRootCauseInstanceOf(JSchException.class);
    }

    @Test
    void streamUploadsWriteDirectlyAndReportFailures() throws Exception {
        String path = service.uploadStreamAsync("out.csv", new ByteArrayInputStream(new byte[2]), 2, "RIDES",
                List.of(info), DIRECT).get();
        assertThat(path).isEqualTo("/in/out.csv");

        info.setRemoteDir("/slash/");
        assertThat(service.uploadStreamAsync("o.csv", new ByteArrayInputStream(new byte[2]), 2, "RIDES", List.of(info),
                DIRECT).get()).isEqualTo("/slash/o.csv");

        assertThatThrownBy(() -> service.uploadStreamAsync("f", null, 0, "P", List.of(info), DIRECT))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.uploadStreamAsync(null, new ByteArrayInputStream(new byte[1]), 0, "P",
                List.of(info), DIRECT)).isInstanceOf(NullPointerException.class);
        CompletableFuture<String> noStorage = service.uploadStreamAsync("f", new ByteArrayInputStream(new byte[1]), 1, "P",
                List.of(), DIRECT);
        assertThatThrownBy(noStorage::join).hasRootCauseInstanceOf(IllegalStateException.class);

        doThrow(new SftpException(4, "failure")).when(channel).put(any(InputStream.class), anyString());
        CompletableFuture<String> failing = service.uploadStreamAsync("f", new ByteArrayInputStream(new byte[1]), 1, "P",
                List.of(info), DIRECT);
        assertThatThrownBy(failing::join).hasRootCauseInstanceOf(SftpException.class);
    }

    @Test
    void onlySftpStorageIsConsidered() {
        FileStorageInfo cloud = new FileStorageInfo();
        cloud.setProvider(StorageCategoryEnum.CLOUD);

        assertThat(service.getFileStorageInfo(java.util.Arrays.asList(null, cloud, info))).isSameAs(info);
        assertThat(service.getFileStorageInfo(List.of(cloud))).isNull();
    }

    @Test
    void resilienceFallbacksTranslateTheFailure() {
        Throwable cause = new IllegalStateException("open");
        assertThatThrownBy(() -> org.springframework.test.util.ReflectionTestUtils.invokeMethod(service,
                "downloadFileFromSftpFallback", "f", "P", List.of(info), cause)).isInstanceOf(SftpDownloadException.class);
        CompletableFuture<String> bytes = org.springframework.test.util.ReflectionTestUtils.invokeMethod(service,
                "uploadByteFileAsyncFallback", "f", CompletableFuture.completedFuture(new byte[0]), "P", List.of(info),
                DIRECT, cause);
        assertThatThrownBy(bytes::join).hasCauseInstanceOf(SftpDownloadException.class);
        CompletableFuture<String> stream = org.springframework.test.util.ReflectionTestUtils.invokeMethod(service,
                "uploadStreamAsyncFallback", "f", new ByteArrayInputStream(new byte[0]), 0L, "P", List.of(info), DIRECT,
                cause);
        assertThatThrownBy(stream::join).hasCauseInstanceOf(SftpDownloadException.class);
    }
}
