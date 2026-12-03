package com.railcab.config.workspace.adapter.out.jpa;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Spring Data repository behind {@link WorkspaceItemJpaAdapter}. */
public interface WorkspaceItemJpaRepository
        extends JpaRepository<WorkspaceItemEntity, String>, JpaSpecificationExecutor<WorkspaceItemEntity> {

    /** Deletes by organization and id, so an id of another organization deletes nothing. */
    @Modifying
    @Query("delete from WorkspaceItemEntity w where w.tenantId = :tenantId and w.id = :id")
    int deleteByTenantAndId(@Param("tenantId") String tenantId, @Param("id") String id);
}
