package com.railcab.ims.integration.repository.mongo;

import org.springframework.data.mongodb.repository.MongoRepository;

import com.railcab.ims.enums.ImsEnums.IntegrationMessageStatus;
import com.railcab.ims.integration.persistence.mongo.InboundIntegrationMessageDocument;

interface InboundIntegrationMessageMongoSpringRepository
        extends MongoRepository<InboundIntegrationMessageDocument, String> {
    long countByStatus(IntegrationMessageStatus status);
}
