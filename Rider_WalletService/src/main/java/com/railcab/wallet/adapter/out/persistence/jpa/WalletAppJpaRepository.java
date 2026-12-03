package com.railcab.wallet.adapter.out.persistence.jpa;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

/** Spring Data access to {@code wallet_app}. */
interface WalletAppJpaRepository extends JpaRepository<WalletAppEntity, String> {

    List<WalletAppEntity> findAllByOrderByAppCodeAsc();

    /** @return 1 when the row was inserted, 0 when the code already existed */
    @Modifying
    @Query(value = "INSERT INTO wallet_app (app_code, display_name, enabled, can_issue, can_consume, created_at, updated_at, version) "
            + "VALUES (:code, :name, :enabled, :canIssue, :canConsume, :now, :now, 0) ON CONFLICT (app_code) DO NOTHING",
            nativeQuery = true)
    int insertIfAbsent(@Param("code") String code, @Param("name") String name, @Param("enabled") boolean enabled,
                       @Param("canIssue") boolean canIssue, @Param("canConsume") boolean canConsume,
                       @Param("now") Instant now);
}
