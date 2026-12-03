package com.railcab.reports.tenant;

import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Component;

import com.railcab.reports.constants.ReportsConstants;

/** {@link TenantDirectory} over MongoDB: the distinct owners of the system configurations (read below the tenant scope). */
@Component
@ConditionalOnProperty(prefix = "railcab.reports.persistence", name = "type", havingValue = "mongo", matchIfMissing = true)
public class MongoTenantDirectory implements TenantDirectory {

    private final MongoTemplate mongoTemplate;

    public MongoTenantDirectory(@Qualifier("mongoTemplate") MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public List<String> listTenantIds() {
        // Driver-level call: deliberately not narrowed to one organization, it only reads the owner ids.
        return mongoTemplate.getCollection(ReportsConstants.C001SYSTEMCONFIGURATION)
                .distinct(TenantConstants.FIELD_OWNER_TENANT_ID, String.class)
                .into(new ArrayList<>());
    }
}
