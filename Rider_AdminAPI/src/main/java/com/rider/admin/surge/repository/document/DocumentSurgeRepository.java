package com.rider.admin.surge.repository.document;

import com.rider.admin.shared.persistence.DocQuery;
import com.rider.admin.shared.persistence.DocumentStore;
import com.rider.admin.surge.model.SurgeHistory;
import com.rider.admin.surge.repository.SurgeRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/** DocumentStore-backed (Mongo or Postgres, per rider.admin.persistence.type) adapter for {@link SurgeRepository}. */
@Repository
public class DocumentSurgeRepository implements SurgeRepository {

    private final DocumentStore store;

    public DocumentSurgeRepository(DocumentStore store) {
        this.store = store;
    }

    @Override
    public List<SurgeHistory> findHistoryByZone(String zoneId) {
        return store.find(SurgeHistory.class, DocQuery.where("zoneId", zoneId));
    }

    @Override
    public SurgeHistory saveHistory(SurgeHistory h) {
        return store.save(h);
    }
}
