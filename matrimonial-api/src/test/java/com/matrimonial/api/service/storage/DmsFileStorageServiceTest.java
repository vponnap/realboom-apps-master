package com.matrimonial.api.service.storage;

import com.matrimonial.api.config.DmsProperties;
import com.matrimonial.api.domain.MediaRecord;
import com.matrimonial.api.repository.MediaRecordStore;
import com.railcab.resilient.DownstreamUnavailableException;
import org.junit.jupiter.api.Test;

import org.springframework.http.HttpHeaders;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Files live in DMS; the app keeps a record per file and still serves files saved before the move. */
class DmsFileStorageServiceTest {

    private final MediaRecordStore records = mock(MediaRecordStore.class);
    private final DmsClient dms = mock(DmsClient.class);
    private final DmsFileStorageService storage = new DmsFileStorageService(records, dms);

    @Test
    void aFileGoesToDmsAndTheAppKeepsARecordWhoseIdIsTheReference() {
        when(dms.upload(eq("u1"), eq("file.jpg"), eq("image/jpeg"), any(), isNull())).thenReturn(new DmsClient.Uploaded("doc-1", "matrimony-media/u1/abc_file.jpg", "CLEAN"));
        when(records.create(any())).thenAnswer(call -> {
            MediaRecord record = call.getArgument(0);
            record.setId("media-1");
            return record;
        });

        String ref = storage.store(new byte[] {1, 2, 3}, "image/jpeg", "u1");

        assertThat(ref).isEqualTo("media-1");
        verify(records).create(org.mockito.ArgumentMatchers.argThat(r -> "doc-1".equals(r.getDmsDocumentId())
                && "matrimony-media/u1/abc_file.jpg".equals(r.getDmsObjectKey()) && r.getLegacyContent() == null && r.getSizeBytes() == 3));
    }

    @Test
    void ifTheRecordCannotBeSavedTheUploadedFileIsRemovedAgain() {
        when(dms.upload(anyString(), anyString(), anyString(), any(), any())).thenReturn(new DmsClient.Uploaded("doc-1", "k", "CLEAN"));
        when(records.create(any())).thenThrow(new IllegalStateException("db down"));

        assertThatThrownBy(() -> storage.store(new byte[] {1}, "image/png", "u1")).isInstanceOf(IllegalStateException.class);

        verify(dms).delete("doc-1", "u1");
    }

    @Test
    void anOutageOfDmsStopsTheUploadAndLeavesNoRecord() {
        when(dms.upload(anyString(), anyString(), anyString(), any(), any())).thenThrow(
                new DownstreamUnavailableException("dms", DownstreamUnavailableException.Reason.TIMEOUT, new RuntimeException()));

        assertThatThrownBy(() -> storage.store(new byte[] {1}, "image/png", "u1")).isInstanceOf(DownstreamUnavailableException.class);

        verify(records, never()).create(any());
    }

    @Test
    void aFileInDmsIsReadFromDmsAndAnOldFileFromItsRecord() {
        when(records.findById("new")).thenReturn(Optional.of(MediaRecord.builder().id("new").ownerId("u1").contentType("image/png")
                .dmsDocumentId("doc-1").dmsObjectKey("matrimony-media/u1/x.png").build()));
        when(dms.download("matrimony-media/u1/x.png", "u1")).thenReturn(new byte[] {9});
        when(records.findById("old")).thenReturn(Optional.of(MediaRecord.builder().id("old").ownerId("u1").contentType("image/jpeg")
                .legacyContent(new byte[] {7, 7}).build()));
        when(records.findById("gone")).thenReturn(Optional.empty());

        assertThat(storage.retrieve("new").orElseThrow().getContent()).containsExactly(9);
        assertThat(storage.retrieve("old").orElseThrow().getContent()).containsExactly(7, 7);
        assertThat(storage.retrieve("old").orElseThrow().getContentType()).isEqualTo("image/jpeg");
        assertThat(storage.retrieve("gone")).isEmpty();
        verify(dms, never()).download(eq("old"), anyString());
    }

    private static WebClientResponseException notFound() {
        return WebClientResponseException.create(404, "Not Found", HttpHeaders.EMPTY, new byte[0], null);
    }

    private static MediaRecord storedUnder(String key) {
        return MediaRecord.builder().id("m1").ownerId("u1").contentType("image/png").dmsDocumentId("doc-1").dmsObjectKey(key).build();
    }

    @Test
    void aFileSavedUnderAKeyDmsNoLongerServesIsFoundAgainByItsDocumentId() {
        when(records.findById("m1")).thenReturn(Optional.of(storedUnder("matrimony-media/u1/x.png")));
        when(dms.download("matrimony-media/u1/x.png", "u1")).thenThrow(notFound());
        when(dms.describe("doc-1")).thenReturn(new DmsClient.Described("doc-1", "org-1/matrimony-media/general/u1/x.png", "image/png", 1, "CLEAN"));
        when(dms.download("org-1/matrimony-media/general/u1/x.png", "u1")).thenReturn(new byte[] {5});

        assertThat(storage.retrieve("m1").orElseThrow().getContent()).containsExactly(5);
    }

    @Test
    void aFileDmsDoesNotHaveAtAllIsReportedMissingNotAsAServerError() {
        when(records.findById("m1")).thenReturn(Optional.of(storedUnder("k")));
        when(dms.download("k", "u1")).thenThrow(notFound());
        when(dms.describe("doc-1")).thenThrow(notFound());

        assertThat(storage.retrieve("m1")).isEmpty();
    }

    @Test
    void whenDmsReportsTheSameKeyThereIsNoPointRetryingIt() {
        when(records.findById("m1")).thenReturn(Optional.of(storedUnder("k")));
        when(dms.download("k", "u1")).thenThrow(notFound());
        when(dms.describe("doc-1")).thenReturn(new DmsClient.Described("doc-1", "k", "image/png", 1, "CLEAN"));

        assertThat(storage.retrieve("m1")).isEmpty();
        verify(dms, org.mockito.Mockito.times(1)).download("k", "u1");
    }

    @Test
    void aRecordWithoutADmsDocumentIdIsReportedMissingWhenDmsHasNoFile() {
        when(records.findById("m1")).thenReturn(Optional.of(MediaRecord.builder().id("m1").ownerId("u1").dmsObjectKey("k").build()));
        when(dms.download("k", "u1")).thenThrow(notFound());

        assertThat(storage.retrieve("m1")).isEmpty();
        verify(dms, never()).describe(anyString());
    }

    @Test
    void deletingRemovesTheDmsFileAndTheRecordEvenIfDmsRefuses() {
        when(records.findById("m1")).thenReturn(Optional.of(MediaRecord.builder().id("m1").ownerId("u1").dmsDocumentId("doc-1").build()));
        doThrow(new IllegalStateException("legal hold")).when(dms).delete("doc-1", "u1");

        storage.delete("m1");

        verify(records).deleteById("m1");
    }

    @Test
    void verificationIsKeptByTheApp() {
        storage.markVerified("m1", "reviewer");
        verify(records).markVerified("m1", "reviewer");

        when(records.anyVerified(List.of("m1"))).thenReturn(true);
        assertThat(storage.hasAnyVerifiedPhoto(List.of("m1"))).isTrue();
    }

    @Test
    void theFileNameCarriesTheRightExtensionForTheContentType() {
        assertThat(DmsFileStorageService.extensionOf("image/jpeg")).isEqualTo(".jpg");
        assertThat(DmsFileStorageService.extensionOf("IMAGE/PNG; charset=x")).isEqualTo(".png");
        assertThat(DmsFileStorageService.extensionOf("application/pdf")).isEqualTo(".pdf");
        assertThat(DmsFileStorageService.extensionOf("application/x-unknown")).isEqualTo(".bin");
        assertThat(DmsFileStorageService.extensionOf(null)).isEqualTo(".bin");
    }

    @Test
    void theMigratorMovesLegacyFilesAndSkipsOnesDmsRefuses() {
        MediaRecord good = MediaRecord.builder().id("a").ownerId("u1").contentType("image/jpeg").legacyContent(new byte[] {1}).build();
        MediaRecord bad = MediaRecord.builder().id("b").ownerId("u2").contentType("image/gif").legacyContent(new byte[] {2}).build();
        when(records.findLegacy(anyInt())).thenReturn(List.of(good, bad)).thenReturn(List.of(bad)).thenReturn(List.of());
        when(dms.upload(eq("u1"), anyString(), anyString(), any(), eq(DmsUploadPurpose.LEGACY_MIGRATION))).thenReturn(new DmsClient.Uploaded("doc-a", "k/a", "CLEAN"));
        when(dms.upload(eq("u2"), anyString(), anyString(), any(), eq(DmsUploadPurpose.LEGACY_MIGRATION))).thenThrow(new IllegalStateException("type not allowed"));

        int[] result = new LegacyMediaMigrator(new DmsProperties(), records, dms).migrateAll();

        assertThat(result).containsExactly(1, 1);
        verify(records).markMigrated("a", "doc-a", "k/a");
        verify(records, never()).markMigrated(eq("b"), anyString(), anyString());
    }

    @Test
    void anOnboardingImageThatPassedTheScanIsAdoptedAsAVerifiedFileWithoutCopying() {
        when(dms.describe("doc-9")).thenReturn(new DmsClient.Described("doc-9", "profile_photo/u-1/self.jpg", "image/jpeg", 2048, "CLEAN"));
        when(records.create(any())).thenAnswer(call -> {
            MediaRecord record = call.getArgument(0);
            record.setId("media-9");
            return record;
        });

        assertThat(storage.adopt("doc-9", "u-1", true)).isEqualTo("media-9");

        verify(records).create(org.mockito.ArgumentMatchers.argThat(r -> "doc-9".equals(r.getDmsDocumentId())
                && "profile_photo/u-1/self.jpg".equals(r.getDmsObjectKey()) && r.isVerified() && "onboarding".equals(r.getVerifiedByUserId())));
        verify(dms, never()).upload(anyString(), anyString(), anyString(), any(), any());
    }

    @Test
    void aFileThatFailedTheScanOrIsNotAnImageIsNotAdopted() {
        when(dms.describe("bad")).thenReturn(new DmsClient.Described("bad", "k", "image/jpeg", 1, "INFECTED"));
        when(dms.describe("pdf")).thenReturn(new DmsClient.Described("pdf", "k", "application/pdf", 1, "CLEAN"));

        assertThatThrownBy(() -> storage.adopt("bad", "u-1", true)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> storage.adopt("pdf", "u-1", true)).isInstanceOf(IllegalArgumentException.class);
        verify(records, never()).create(any());
    }
}
