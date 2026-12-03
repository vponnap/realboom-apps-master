package com.railcab.config.qa.adapter.out.jpa;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.railcab.config.qa.adapter.out.QaPaging;
import com.railcab.config.qa.adapter.out.QaPersistenceConstants;
import com.railcab.config.qa.domain.QaConstants;
import com.railcab.config.qa.domain.QaEndpoint;
import com.railcab.config.qa.domain.QaEndpointFilter;
import com.railcab.config.qa.domain.QaEndpointRepository;
import com.railcab.config.qa.domain.QaEndpointSlice;

/** JPA implementation of {@link QaEndpointRepository}; active when {@code railcab.config.persistence.type=postgres}. */
@Repository
@ConditionalOnProperty(prefix = "railcab.config.persistence", name = "type", havingValue = "postgres")
public class QaEndpointJpaAdapter implements QaEndpointRepository {

    private static final Sort BY_MODULE = Sort.by(Sort.Order.asc(QaPersistenceConstants.FIELD_MODULE),
            Sort.Order.asc(QaPersistenceConstants.FIELD_SUB_MODULE), Sort.Order.asc(QaPersistenceConstants.FIELD_PATH),
            Sort.Order.asc(QaPersistenceConstants.FIELD_METHOD), Sort.Order.asc(QaPersistenceConstants.FIELD_ID));

    private final QaEndpointJpaRepository jpa;

    public QaEndpointJpaAdapter(QaEndpointJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    @Transactional(readOnly = true)
    public List<QaEndpoint> findAll(int limit) {
        return jpa.findAll(QaPaging.of(0, limit, BY_MODULE, QaConstants.MAX_ENDPOINT_ROWS)).stream()
                .map(QaEndpointJpaAdapter::toDomain).toList();
    }

    @Override
    @Transactional
    public void saveAll(Collection<QaEndpoint> endpoints) {
        // Saving an entity with a given id first SELECTs it (merge). Loading the stored rows a chunk at a time puts them in the
        // session, so a catalog sync of about a thousand rows costs a few SELECTs instead of one per row; with JDBC batching
        // (application-postgres.properties) the UPDATEs go out in batches too. Without this the sync outlasted the gateway's 10 s limit.
        List<String> ids = endpoints.stream().map(QaEndpoint::id).toList();
        for (int from = 0; from < ids.size(); from += QaPersistenceConstants.SAVE_PRELOAD_CHUNK) {
            jpa.findAllById(ids.subList(from, Math.min(ids.size(), from + QaPersistenceConstants.SAVE_PRELOAD_CHUNK)));
        }
        jpa.saveAllAndFlush(endpoints.stream().map(QaEndpointJpaAdapter::toEntity).toList());
    }

    @Override
    @Transactional
    public void deleteAllById(Collection<String> ids) {
        jpa.deleteAllByIdInBatch(ids);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<QaEndpoint> findById(String id) {
        return jpa.findById(id).map(QaEndpointJpaAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public QaEndpointSlice search(QaEndpointFilter filter, int page, int size) {
        Page<QaEndpointEntity> result = jpa.findAll(QaEndpointSpecifications.of(filter),
                QaPaging.of(page, size, BY_MODULE, QaConstants.MAX_EXPORT_ROWS));
        return new QaEndpointSlice(result.getContent().stream().map(QaEndpointJpaAdapter::toDomain).toList(),
                result.getTotalElements());
    }

    private static QaEndpointEntity toEntity(QaEndpoint e) {
        QaEndpointEntity x = new QaEndpointEntity();
        x.setId(e.id());
        x.setMethod(e.method());
        x.setPath(e.path());
        x.setPrivilegeName(e.privilegeName());
        x.setPrivilegeId(e.privilegeId());
        x.setService(e.service());
        x.setModule(e.module());
        x.setSubModule(e.subModule());
        x.setOperation(e.operation());
        x.setDescription(e.description());
        x.setDocumented(e.documented());
        x.setHitCount(e.hitCount());
        x.setCallCount(e.callCount());
        x.setLastHitAt(e.lastHitAt());
        x.setLastHitRunId(e.lastHitRunId());
        x.setMappedTestKeys(e.mappedTestKeys());
        x.setFirstSeenAt(e.firstSeenAt());
        x.setSyncedAt(e.syncedAt());
        return x;
    }

    private static QaEndpoint toDomain(QaEndpointEntity x) {
        return new QaEndpoint(x.getId(), x.getMethod(), x.getPath(), x.getPrivilegeName(), x.getPrivilegeId(), x.getService(),
                x.getModule(), x.getSubModule(), x.getOperation(), x.getDescription(), x.isDocumented(), x.getHitCount(),
                x.getCallCount(), x.getLastHitAt(), x.getLastHitRunId(),
                x.getMappedTestKeys() == null ? List.of() : List.copyOf(x.getMappedTestKeys()), x.getFirstSeenAt(), x.getSyncedAt());
    }
}
