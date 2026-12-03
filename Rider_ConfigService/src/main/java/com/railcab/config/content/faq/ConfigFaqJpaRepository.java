package com.railcab.config.content.faq;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** Spring Data repository behind {@link ConfigFaqJpaAdapter}. */
public interface ConfigFaqJpaRepository extends JpaRepository<ConfigFaq, Long>, JpaSpecificationExecutor<ConfigFaq> {
}
