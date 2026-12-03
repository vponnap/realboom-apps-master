package com.railcab.config.qa.adapter.out.mongo;

import java.util.List;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

import com.railcab.config.common.CommonConstants;
import com.railcab.config.qa.adapter.out.QaPersistenceConstants;
import com.railcab.config.qa.domain.QaConstants;
import com.railcab.config.qa.domain.QaDocument;
import com.railcab.config.qa.domain.QaDocumentInfo;
import com.railcab.config.qa.domain.QaDocumentRepository;

/** MongoDB implementation of {@link QaDocumentRepository}; active when {@code railcab.config.persistence.type=mongo}. */
@Repository
@ConditionalOnProperty(prefix = "railcab.config.persistence", name = "type", havingValue = "mongo")
public class QaDocumentMongoAdapter implements QaDocumentRepository {

    private static final Sort RECENT_FIRST = Sort.by(Sort.Order.desc(QaPersistenceConstants.FIELD_UPDATED_AT),
            Sort.Order.asc(QaPersistenceConstants.FIELD_MONGO_ID));

    private final MongoTemplate mongo;

    public QaDocumentMongoAdapter(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    @Override
    public void save(QaDocument document) {
        QaDocumentDocument d = new QaDocumentDocument();
        d.setName(document.name());
        d.setTitle(document.title());
        d.setMarkdown(document.markdown());
        d.setSizeBytes(document.sizeBytes());
        d.setUpdatedAt(document.updatedAt());
        d.setCategory(document.category());
        d.setModule(document.module());
        mongo.save(d);
    }

    @Override
    public Optional<QaDocument> findByName(String name) {
        return Optional.ofNullable(mongo.findById(name, QaDocumentDocument.class))
                .map(d -> new QaDocument(d.getName(), d.getTitle(), d.getMarkdown(), d.getUpdatedAt(), categoryOf(d), d.getModule()));
    }

    @Override
    public List<QaDocumentInfo> findInfos(String category, int limit) {
        Query query = new Query().with(RECENT_FIRST).limit(Math.min(Math.max(limit, 1), CommonConstants.MAX_LIST_SIZE));
        if (category != null) {
            // documents stored before the categories existed have none and are QA documents
            Criteria equal = Criteria.where(QaPersistenceConstants.FIELD_CATEGORY).is(category);
            query.addCriteria(QaConstants.CATEGORY_QA.equals(category) ? new Criteria().orOperator(equal,
                    Criteria.where(QaPersistenceConstants.FIELD_CATEGORY).exists(false)) : equal);
        }
        query.fields().exclude(QaPersistenceConstants.FIELD_MARKDOWN);
        return mongo.find(query, QaDocumentDocument.class).stream().map(d -> new QaDocumentInfo(d.getName(), d.getTitle(),
                d.getUpdatedAt(), d.getSizeBytes(), categoryOf(d), d.getModule())).toList();
    }

    @Override
    public boolean deleteByName(String name) {
        return mongo.remove(new Query(Criteria.where(QaPersistenceConstants.FIELD_MONGO_ID).is(name)), QaDocumentDocument.class)
                .getDeletedCount() > 0;
    }

    private static String categoryOf(QaDocumentDocument d) {
        return d.getCategory() == null ? QaConstants.CATEGORY_QA : d.getCategory();
    }
}
