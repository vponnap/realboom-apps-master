package com.railcab.config.workspace.adapter.out.jpa;

import com.railcab.config.workspace.adapter.out.WorkspacePersistenceConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.railcab.config.persistence.PageRequests;
import com.railcab.config.workspace.domain.WorkspaceItem;
import com.railcab.config.workspace.domain.WorkspaceItemRepository;
import com.railcab.config.workspace.domain.WorkspaceQuery;
import com.railcab.config.workspace.domain.WorkspaceVisibility;

import jakarta.persistence.criteria.Predicate;

/** JPA implementation of {@link WorkspaceItemRepository}; active when {@code railcab.config.persistence.type=postgres}. */
@Repository
@ConditionalOnProperty(prefix = "railcab.config.persistence", name = "type", havingValue = "postgres")
public class WorkspaceItemJpaAdapter implements WorkspaceItemRepository {

    /** Stable newest-first order. */
    private static final Sort NEWEST_FIRST = Sort.by(Sort.Order.desc(WorkspacePersistenceConstants.FIELD_CREATED_AT),
            Sort.Order.asc(WorkspacePersistenceConstants.FIELD_ID));

    private final WorkspaceItemJpaRepository jpa;

    public WorkspaceItemJpaAdapter(WorkspaceItemJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    @Transactional
    public WorkspaceItem save(WorkspaceItem item) {
        return toDomain(jpa.saveAndFlush(toEntity(item)));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<WorkspaceItem> findById(String tenantId, String id) {
        return jpa.findById(id).filter(e -> tenantId.equals(e.getTenantId())).map(WorkspaceItemJpaAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<WorkspaceItem> search(WorkspaceQuery query, int page, int size) {
        return jpa.findAll(specification(query), PageRequests.of(page, size, NEWEST_FIRST)).stream()
                .map(WorkspaceItemJpaAdapter::toDomain).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public long count(WorkspaceQuery query) {
        return jpa.count(specification(query));
    }

    @Override
    @Transactional
    public boolean delete(String tenantId, String id) {
        return jpa.deleteByTenantAndId(tenantId, id) > 0;
    }

    /** The organization first, then what the viewer may see within the scope, then the narrowing fields. */
    static Specification<WorkspaceItemEntity> specification(WorkspaceQuery query) {
        return (root, ignored, cb) -> {
            List<Predicate> all = new ArrayList<>();
            all.add(cb.equal(root.get(WorkspacePersistenceConstants.FIELD_TENANT_ID), query.tenantId()));
            Predicate owner = cb.equal(root.get(WorkspacePersistenceConstants.FIELD_OWNER_ID), query.viewerId());
            Predicate assignee = cb.equal(root.get(WorkspacePersistenceConstants.FIELD_ASSIGNEE_ID), query.viewerId());
            Predicate shared = cb.equal(root.get(WorkspacePersistenceConstants.FIELD_VISIBILITY), WorkspaceVisibility.SHARED);
            switch (query.scope()) {
                case MINE -> all.add(owner);
                case ASSIGNED -> all.add(assignee);
                case INVOLVED -> all.add(cb.or(owner, assignee));
                case SHARED -> all.add(shared);
                case VISIBLE -> all.add(cb.or(shared, owner, assignee));
            }
            if (query.kinds() != null && !query.kinds().isEmpty()) {
                all.add(root.get(WorkspacePersistenceConstants.FIELD_KIND).in(query.kinds()));
            }
            if (query.status() != null) {
                all.add(cb.equal(root.get(WorkspacePersistenceConstants.FIELD_STATUS), query.status()));
            }
            if (query.priority() != null) {
                all.add(cb.equal(root.get(WorkspacePersistenceConstants.FIELD_PRIORITY), query.priority()));
            }
            if (query.refType() != null) {
                all.add(cb.equal(root.get(WorkspacePersistenceConstants.FIELD_REF_TYPE), query.refType()));
            }
            if (query.refId() != null) {
                all.add(cb.equal(root.get(WorkspacePersistenceConstants.FIELD_REF_ID), query.refId()));
            }
            if (query.dueBefore() != null) {
                all.add(cb.lessThanOrEqualTo(root.get(WorkspacePersistenceConstants.FIELD_DUE_AT), query.dueBefore()));
            }
            if (query.remindBefore() != null) {
                all.add(cb.lessThanOrEqualTo(root.get(WorkspacePersistenceConstants.FIELD_REMIND_AT), query.remindBefore()));
            }
            return cb.and(all.toArray(Predicate[]::new));
        };
    }

    private static WorkspaceItemEntity toEntity(WorkspaceItem i) {
        WorkspaceItemEntity e = new WorkspaceItemEntity();
        e.setId(i.id());
        e.setTenantId(i.tenantId());
        e.setKind(i.kind());
        e.setTitle(i.title());
        e.setBody(i.body());
        e.setOwnerId(i.ownerId());
        e.setAssigneeId(i.assigneeId());
        e.setVisibility(i.visibility());
        e.setStatus(i.status());
        e.setPriority(i.priority());
        e.setDueAt(i.dueAt());
        e.setRemindAt(i.remindAt());
        e.setRefType(i.refType());
        e.setRefId(i.refId());
        e.setCreatedAt(i.createdAt());
        e.setUpdatedAt(i.updatedAt());
        e.setCompletedAt(i.completedAt());
        return e;
    }

    private static WorkspaceItem toDomain(WorkspaceItemEntity e) {
        return new WorkspaceItem(e.getId(), e.getTenantId(), e.getKind(), e.getTitle(), e.getBody(), e.getOwnerId(),
                e.getAssigneeId(), e.getVisibility(), e.getStatus(), e.getPriority(), e.getDueAt(), e.getRemindAt(),
                e.getRefType(), e.getRefId(), e.getCreatedAt(), e.getUpdatedAt(), e.getCompletedAt());
    }
}
