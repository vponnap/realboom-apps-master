package com.railcab.config.workspace.adapter.out.mongo;

import com.railcab.config.workspace.adapter.out.WorkspacePersistenceConstants;
import com.railcab.config.common.CommonConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

import com.railcab.config.workspace.domain.WorkspaceItem;
import com.railcab.config.workspace.domain.WorkspaceItemRepository;
import com.railcab.config.workspace.domain.WorkspaceQuery;
import com.railcab.config.workspace.domain.WorkspaceVisibility;

/** MongoDB implementation of {@link WorkspaceItemRepository}; active when {@code railcab.config.persistence.type=mongo}. */
@Repository
@ConditionalOnProperty(prefix = "railcab.config.persistence", name = "type", havingValue = "mongo")
public class WorkspaceItemMongoAdapter implements WorkspaceItemRepository {

    private static final Sort NEWEST_FIRST = Sort.by(Sort.Order.desc(WorkspacePersistenceConstants.FIELD_CREATED_AT),
            Sort.Order.asc(WorkspacePersistenceConstants.FIELD_MONGO_ID));

    private final MongoTemplate mongo;

    public WorkspaceItemMongoAdapter(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    @Override
    public WorkspaceItem save(WorkspaceItem item) {
        return toDomain(mongo.save(toDocument(item)));
    }

    @Override
    public Optional<WorkspaceItem> findById(String tenantId, String id) {
        Query query = new Query(Criteria.where(WorkspacePersistenceConstants.FIELD_MONGO_ID).is(id).and(WorkspacePersistenceConstants.FIELD_TENANT_ID).is(tenantId));
        return Optional.ofNullable(mongo.findOne(query, WorkspaceItemDocument.class)).map(WorkspaceItemMongoAdapter::toDomain);
    }

    @Override
    public List<WorkspaceItem> search(WorkspaceQuery query, int page, int size) {
        int safeSize = Math.min(Math.max(size, 1), CommonConstants.MAX_LIST_SIZE);
        Query q = criteria(query).with(NEWEST_FIRST).skip((long) Math.max(page, 0) * safeSize).limit(safeSize);
        return mongo.find(q, WorkspaceItemDocument.class).stream().map(WorkspaceItemMongoAdapter::toDomain).toList();
    }

    @Override
    public long count(WorkspaceQuery query) {
        return mongo.count(criteria(query), WorkspaceItemDocument.class);
    }

    @Override
    public boolean delete(String tenantId, String id) {
        Query query = new Query(Criteria.where(WorkspacePersistenceConstants.FIELD_MONGO_ID).is(id).and(WorkspacePersistenceConstants.FIELD_TENANT_ID).is(tenantId));
        return mongo.remove(query, WorkspaceItemDocument.class).getDeletedCount() > 0;
    }

    /** The organization first, then what the viewer may see within the scope, then the narrowing fields. */
    static Query criteria(WorkspaceQuery query) {
        List<Criteria> all = new ArrayList<>();
        all.add(Criteria.where(WorkspacePersistenceConstants.FIELD_TENANT_ID).is(query.tenantId()));
        Criteria owner = Criteria.where(WorkspacePersistenceConstants.FIELD_OWNER_ID).is(query.viewerId());
        Criteria assignee = Criteria.where(WorkspacePersistenceConstants.FIELD_ASSIGNEE_ID).is(query.viewerId());
        Criteria shared = Criteria.where(WorkspacePersistenceConstants.FIELD_VISIBILITY).is(WorkspaceVisibility.SHARED);
        switch (query.scope()) {
            case MINE -> all.add(owner);
            case ASSIGNED -> all.add(assignee);
            case INVOLVED -> all.add(new Criteria().orOperator(owner, assignee));
            case SHARED -> all.add(shared);
            case VISIBLE -> all.add(new Criteria().orOperator(shared, owner, assignee));
        }
        if (query.kinds() != null && !query.kinds().isEmpty()) {
            all.add(Criteria.where(WorkspacePersistenceConstants.FIELD_KIND).in(query.kinds()));
        }
        if (query.status() != null) {
            all.add(Criteria.where(WorkspacePersistenceConstants.FIELD_STATUS).is(query.status()));
        }
        if (query.priority() != null) {
            all.add(Criteria.where(WorkspacePersistenceConstants.FIELD_PRIORITY).is(query.priority()));
        }
        if (query.refType() != null) {
            all.add(Criteria.where(WorkspacePersistenceConstants.FIELD_REF_TYPE).is(query.refType()));
        }
        if (query.refId() != null) {
            all.add(Criteria.where(WorkspacePersistenceConstants.FIELD_REF_ID).is(query.refId()));
        }
        if (query.dueBefore() != null) {
            all.add(Criteria.where(WorkspacePersistenceConstants.FIELD_DUE_AT).lte(query.dueBefore()));
        }
        if (query.remindBefore() != null) {
            all.add(Criteria.where(WorkspacePersistenceConstants.FIELD_REMIND_AT).lte(query.remindBefore()));
        }
        return new Query(new Criteria().andOperator(all));
    }

    private static WorkspaceItemDocument toDocument(WorkspaceItem i) {
        WorkspaceItemDocument d = new WorkspaceItemDocument();
        d.setId(i.id());
        d.setTenantId(i.tenantId());
        d.setKind(i.kind());
        d.setTitle(i.title());
        d.setBody(i.body());
        d.setOwnerId(i.ownerId());
        d.setAssigneeId(i.assigneeId());
        d.setVisibility(i.visibility());
        d.setStatus(i.status());
        d.setPriority(i.priority());
        d.setDueAt(i.dueAt());
        d.setRemindAt(i.remindAt());
        d.setRefType(i.refType());
        d.setRefId(i.refId());
        d.setCreatedAt(i.createdAt());
        d.setUpdatedAt(i.updatedAt());
        d.setCompletedAt(i.completedAt());
        return d;
    }

    private static WorkspaceItem toDomain(WorkspaceItemDocument d) {
        return new WorkspaceItem(d.getId(), d.getTenantId(), d.getKind(), d.getTitle(), d.getBody(), d.getOwnerId(),
                d.getAssigneeId(), d.getVisibility(), d.getStatus(), d.getPriority(), d.getDueAt(), d.getRemindAt(),
                d.getRefType(), d.getRefId(), d.getCreatedAt(), d.getUpdatedAt(), d.getCompletedAt());
    }
}
