package com.railcab.reports.notification.repository.mongo;

import java.util.List;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.stereotype.Repository;

import com.railcab.reports.mongo.ReportsMongoTemplate;
import com.railcab.reports.notification.model.Notification;
import com.railcab.reports.notification.repository.NotificationRepository;

@Repository
@ConditionalOnProperty(prefix = "railcab.reports.persistence", name = "type", havingValue = "mongo", matchIfMissing = true)
public class NotificationMongoRepositoryAdapter implements NotificationRepository {

    private final ReportsMongoTemplate<Notification> mongoTemplate;

    public NotificationMongoRepositoryAdapter(ReportsMongoTemplate<Notification> mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public Notification create(Notification notification) {
        return mongoTemplate.create(notification);
    }

    @Override
    public Notification update(Notification notification) {
        return mongoTemplate.create(notification);
    }

    @Override
    public List<Notification> findUnreadByUserId(String userId) {
        Criteria criteria = Criteria.where("userId").is(userId).and("read").is(false);
        return mongoTemplate.findAllWithCriteria(Notification.class, criteria);
    }

    @Override
    public Optional<Notification> findById(String id) {
        Criteria criteria = Criteria.where("id").is(id);
        return Optional.ofNullable(mongoTemplate.findOneWithCriteria(Notification.class, criteria));
    }
}
