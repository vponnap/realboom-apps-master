package com.railcab.ims.returns.repository.mongo;

import org.springframework.data.mongodb.repository.MongoRepository;

import com.railcab.ims.returns.persistence.mongo.ReturnOrderDocument;

interface ReturnOrderMongoSpringRepository extends MongoRepository<ReturnOrderDocument, String> {
}
