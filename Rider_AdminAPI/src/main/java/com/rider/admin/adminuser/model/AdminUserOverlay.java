package com.rider.admin.adminuser.model;

import com.rider.admin.shared.persistence.DocumentTable;
import lombok.Data;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Admin-panel-only fields for a Rider_UAM user account -- id is the UAM user's own id. UAM owns
 * identity/credentials/roles; this overlay only carries what UAM's UpsertUserRequest has no field
 * for (permissions[], totpEnabled, forcePasswordChange). See AdminUserProxyService.
 */
@Data
@Document(collection = "admin_user_overlays")
@DocumentTable("admin_user_overlays")
public class AdminUserOverlay {

    @Id
    private String id;

    private List<String> permissions = new ArrayList<>();
    private boolean totpEnabled = false;
    private boolean forcePasswordChange = false;

    @CreatedDate
    private Instant createdAt;

    @LastModifiedDate
    private Instant updatedAt;
}
