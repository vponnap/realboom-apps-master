package com.matrimonial.api.service.storage;

import com.matrimonial.api.config.DmsProperties;
import com.matrimonial.api.domain.MediaRecord;
import com.matrimonial.api.repository.MediaRecordStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Moves files saved before the DMS move into DMS, once, at startup, when {@code app.dms.migrate-legacy-on-start} is true.
 * A file that DMS refuses (for example a type it does not accept) is skipped and logged so it cannot hold the rest up; it
 * stays readable locally. Safe to run again: only records still holding local bytes are touched.
 */
@Component
public class LegacyMediaMigrator implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(LegacyMediaMigrator.class);

    private final DmsProperties properties;
    private final MediaRecordStore records;
    private final DmsClient dms;

    public LegacyMediaMigrator(DmsProperties properties, MediaRecordStore records, DmsClient dms) {
        this.properties = properties;
        this.records = records;
        this.dms = dms;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (properties.isMigrateLegacyOnStart()) {
            int[] result = migrateAll();
            log.info("media.migration.done moved={} skipped={}", result[0], result[1]);
        }
    }

    /** @return {moved, skipped} */
    int[] migrateAll() {
        int moved = 0;
        int skipped = 0;
        java.util.Set<String> skippedIds = new java.util.HashSet<>();
        List<MediaRecord> batch;
        do {
            batch = records.findLegacy(StorageConstants.LEGACY_MIGRATION_BATCH).stream().filter(r -> !skippedIds.contains(r.getId())).toList();
            for (MediaRecord record : batch) {
                if (record.getLegacyContent() == null || record.getLegacyContent().length == 0) {
                    skippedIds.add(record.getId());
                    skipped++;
                    continue;
                }
                try {
                    DmsClient.Uploaded uploaded = dms.upload(record.getOwnerId(), StorageConstants.UPLOAD_FILE_BASE_NAME + DmsFileStorageService.extensionOf(record.getContentType()),
                            record.getContentType(), record.getLegacyContent(), DmsUploadPurpose.LEGACY_MIGRATION);
                    records.markMigrated(record.getId(), uploaded.documentId(), uploaded.objectKey());
                    moved++;
                } catch (RuntimeException e) {
                    log.warn("media.migration.skipped id={} reason={}", record.getId(), e.getClass().getSimpleName());
                    skippedIds.add(record.getId());
                    skipped++;
                }
            }
        } while (!batch.isEmpty() && skippedIds.size() < StorageConstants.LEGACY_MIGRATION_BATCH * StorageConstants.LEGACY_MIGRATION_MAX_SKIPPED_BATCHES);
        return new int[] {moved, skipped};
    }
}
