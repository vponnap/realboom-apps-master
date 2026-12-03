package com.railcab.config.qa.adapter.out.jpa;

import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data repository behind {@link QaDocumentJpaAdapter}. */
public interface QaDocumentJpaRepository extends JpaRepository<QaDocumentEntity, String> {

    List<QaDocumentInfoRow> findAllBy(Pageable pageable);

    List<QaDocumentInfoRow> findByCategory(String category, Pageable pageable);
}
