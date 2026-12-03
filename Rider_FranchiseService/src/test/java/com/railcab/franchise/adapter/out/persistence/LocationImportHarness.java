package com.railcab.franchise.adapter.out.persistence;

import com.railcab.franchise.application.LocationImportService;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.location.LocationFilter;
import com.railcab.franchise.support.PostgresTestDatabase;
import com.railcab.franchise.support.RecordingAudit;

/** The import service on a fresh PostgreSQL, for tests outside this package (the stores are package-private). */
public final class LocationImportHarness {

    private final JdbcLocationStore store;
    private final LocationImportService importer;

    public LocationImportHarness() {
        PostgresTestDatabase db = PostgresTestDatabase.fresh();
        store = new JdbcLocationStore(db.jdbc(), db.transaction(), PostgresTestDatabase.CLOCK);
        importer = new LocationImportService(store, new RecordingAudit());
    }

    public LocationImportService importer() {
        return importer;
    }

    /** How many places exist. */
    public long count() {
        return store.search(LocationFilter.none(), new Paging.Query(0, 1)).totalElements();
    }
}
