package com.railcab.config.qa.adapter.out.jpa;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** The number counter behind {@link QaStudioCaseJpaAdapter}. The update takes a row lock, so two creators never get one number. */
public interface QaStudioCounterJpaRepository extends JpaRepository<QaStudioCounterEntity, String> {

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update QaStudioCounterEntity c set c.lastNumber = c.lastNumber + 1 where c.id = :id")
    int increment(@Param("id") String id);

    @Query("select c.lastNumber from QaStudioCounterEntity c where c.id = :id")
    Integer current(@Param("id") String id);
}
