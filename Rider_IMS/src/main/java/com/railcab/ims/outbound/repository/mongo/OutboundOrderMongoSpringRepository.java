package com.railcab.ims.outbound.repository.mongo;

import org.springframework.data.mongodb.repository.MongoRepository;

import com.railcab.ims.outbound.persistence.mongo.OutboundOrderDocument;

interface OutboundOrderMongoSpringRepository extends MongoRepository<OutboundOrderDocument, String> {
}
