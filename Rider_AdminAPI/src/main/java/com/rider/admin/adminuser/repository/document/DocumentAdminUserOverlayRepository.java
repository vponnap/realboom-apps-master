package com.rider.admin.adminuser.repository.document;

import com.rider.admin.adminuser.model.AdminUserOverlay;
import com.rider.admin.adminuser.repository.AdminUserOverlayRepository;
import com.rider.admin.shared.persistence.DocQuery;
import com.rider.admin.shared.persistence.DocumentStore;
import com.rider.admin.shared.repository.DocumentBaseRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** DocumentStore-backed (Mongo or Postgres) adapter for {@link AdminUserOverlayRepository}. */
@Repository
public class DocumentAdminUserOverlayRepository extends DocumentBaseRepository<AdminUserOverlay>
        implements AdminUserOverlayRepository {

    public DocumentAdminUserOverlayRepository(DocumentStore store) {
        super(store);
    }

    @Override
    protected Class<AdminUserOverlay> entityClass() {
        return AdminUserOverlay.class;
    }

    @Override
    public AdminUserOverlay findByIdOrDefault(String uamUserId) {
        return findById(uamUserId).orElseGet(() -> {
            AdminUserOverlay overlay = new AdminUserOverlay();
            overlay.setId(uamUserId);
            return overlay;
        });
    }

    @Override
    public Map<String, AdminUserOverlay> findByIds(List<String> uamUserIds) {
        if (uamUserIds == null || uamUserIds.isEmpty()) {
            return Map.of();
        }
        return find(DocQuery.all().in("id", uamUserIds)).stream()
                .collect(Collectors.toMap(AdminUserOverlay::getId, Function.identity()));
    }
}
