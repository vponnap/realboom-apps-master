package com.railcab.reports.setup.merchant.repository.mongo;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;
import org.springframework.util.StringUtils;

import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.mongo.ReportsMongoTemplate;
import com.railcab.reports.setup.merchant.model.MerchantDirectoryEntry;
import com.railcab.reports.setup.merchant.repository.MerchantDirectoryRepository;
import com.railcab.reports.setup.merchant.repository.MerchantDirectorySearchFilter;

@Repository
@ConditionalOnProperty(prefix = "railcab.reports.persistence", name = "type", havingValue = "mongo", matchIfMissing = true)
public class MerchantDirectoryMongoRepositoryAdapter implements MerchantDirectoryRepository {

    private final ReportsMongoTemplate<MerchantDirectoryEntry> mongoTemplate;

    public MerchantDirectoryMongoRepositoryAdapter(ReportsMongoTemplate<MerchantDirectoryEntry> mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public MerchantDirectoryEntry save(MerchantDirectoryEntry entry) {
        return mongoTemplate.createRecord(entry);
    }

    @Override
    public MerchantDirectoryEntry update(MerchantDirectoryEntry entry) {
        return mongoTemplate.updateRecord(entry, MerchantDirectoryEntry.class);
    }

    @Override
    public List<String> findAllMids() {
        Query query = new Query();
        query.fields().include("mid");
        return mongoTemplate.find(query, MerchantDirectoryEntry.class).stream()
                .map(MerchantDirectoryEntry::getMid)
                .filter(Objects::nonNull)
                .distinct().toList();
    }

    @Override
    public List<String> findAllMidsByProductName(String productName) {
        if (!StringUtils.hasText(productName)) {
            return List.of();
        }
        Query query = new Query(Criteria.where("productName").is(productName));
        query.fields().include("mid");
        return mongoTemplate.find(query, MerchantDirectoryEntry.class).stream()
                .map(MerchantDirectoryEntry::getMid)
                .filter(Objects::nonNull)
                .distinct().toList();
    }

    @Override
    public Optional<MerchantDirectoryEntry> findByIdentity(String id, String productName) {
        Criteria identityCriteria = new Criteria().orOperator(
                Criteria.where(ReportsConstants.ID).is(id),
                Criteria.where("merchantId").is(id),
                Criteria.where("mid").is(id)
        );
        Criteria criteria = StringUtils.hasText(productName)
                ? new Criteria().andOperator(Criteria.where("productName").is(productName), identityCriteria)
                : identityCriteria;
        return Optional.ofNullable(mongoTemplate.findOne(new Query(criteria), MerchantDirectoryEntry.class));
    }

    @Override
    public List<MerchantDirectoryEntry> search(MerchantDirectorySearchFilter filter, int page, int size) {
        Query query = new Query();
        addTextCriteria(query, "merchantId", filter.merchantId());
        addTextCriteria(query, "mid", filter.mid());
        addTextCriteria(query, "merchantName", filter.merchantName());
        addTextCriteria(query, "merchantStatus", filter.merchantStatus());
        addTextCriteria(query, "status", filter.status());
        addTextCriteria(query, "tenantId", filter.tenantId());
        addTextCriteria(query, "organizationId", filter.organizationId());
        addTextCriteria(query, "productName", filter.productName());
        query.with(Sort.by(Sort.Direction.ASC, "productName", "mid"));
        int safePage = Math.max(page, 0);
        int safeSize = size > 0 ? Math.min(size, 1000) : 1000;
        query.skip((long) safePage * safeSize);
        query.limit(safeSize);
        return mongoTemplate.find(query, MerchantDirectoryEntry.class);
    }

    private void addTextCriteria(Query query, String field, String value) {
        if (StringUtils.hasText(value)) {
            query.addCriteria(Criteria.where(field).is(value));
        }
    }

    @Override
    public Optional<MerchantDirectoryEntry> findByProductNameAndMid(String productName, String mid) {
        Query query = new Query(Criteria.where("productName").is(productName).and("mid").is(mid));
        return Optional.ofNullable(mongoTemplate.findOne(query, MerchantDirectoryEntry.class));
    }

    @Override
    public List<MerchantDirectoryEntry> findPageByProductNameAfterMid(String productName, String cursorMid, int pageSize) {
        Criteria criteria = Criteria.where("productName").is(productName);
        if (StringUtils.hasText(cursorMid)) {
            criteria = criteria.and("mid").gt(cursorMid);
        }
        Query query = new Query(criteria).with(Sort.by(Sort.Direction.ASC, "mid")).limit(pageSize);
        return mongoTemplate.find(query, MerchantDirectoryEntry.class);
    }
}
