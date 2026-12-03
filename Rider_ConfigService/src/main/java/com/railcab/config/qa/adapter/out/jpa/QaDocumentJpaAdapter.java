package com.railcab.config.qa.adapter.out.jpa;

import java.util.List;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.railcab.config.qa.adapter.out.QaPaging;
import com.railcab.config.qa.adapter.out.QaPersistenceConstants;
import com.railcab.config.qa.domain.QaDocument;
import com.railcab.config.qa.domain.QaDocumentInfo;
import com.railcab.config.qa.domain.QaDocumentRepository;

/** JPA implementation of {@link QaDocumentRepository}; active when {@code railcab.config.persistence.type=postgres}. */
@Repository
@ConditionalOnProperty(prefix = "railcab.config.persistence", name = "type", havingValue = "postgres")
public class QaDocumentJpaAdapter implements QaDocumentRepository {

    private static final Sort RECENT_FIRST = Sort.by(Sort.Order.desc(QaPersistenceConstants.FIELD_UPDATED_AT),
            Sort.Order.asc(QaPersistenceConstants.FIELD_NAME));

    private final QaDocumentJpaRepository jpa;

    public QaDocumentJpaAdapter(QaDocumentJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    @Transactional
    public void save(QaDocument document) {
        QaDocumentEntity e = new QaDocumentEntity();
        e.setName(document.name());
        e.setTitle(document.title());
        e.setMarkdown(document.markdown());
        e.setSizeBytes(document.sizeBytes());
        e.setUpdatedAt(document.updatedAt());
        e.setCategory(document.category());
        e.setModule(document.module());
        jpa.saveAndFlush(e);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<QaDocument> findByName(String name) {
        return jpa.findById(name).map(e -> new QaDocument(e.getName(), e.getTitle(), e.getMarkdown(), e.getUpdatedAt(),
                e.getCategory(), e.getModule()));
    }

    @Override
    @Transactional(readOnly = true)
    public List<QaDocumentInfo> findInfos(String category, int limit) {
        var page = QaPaging.of(0, limit, RECENT_FIRST, com.railcab.config.qa.domain.QaConstants.MAX_DOCUMENTS);
        List<QaDocumentInfoRow> rows = category == null ? jpa.findAllBy(page) : jpa.findByCategory(category, page);
        return rows.stream().map(r -> new QaDocumentInfo(r.getName(), r.getTitle(), r.getUpdatedAt(), r.getSizeBytes(),
                r.getCategory(), r.getModule())).toList();
    }

    @Override
    @Transactional
    public boolean deleteByName(String name) {
        if (!jpa.existsById(name)) {
            return false;
        }
        jpa.deleteById(name);
        return true;
    }
}
