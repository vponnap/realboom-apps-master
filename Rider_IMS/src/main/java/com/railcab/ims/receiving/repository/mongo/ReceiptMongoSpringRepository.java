package com.railcab.ims.receiving.repository.mongo;

import org.springframework.data.mongodb.repository.MongoRepository;

import com.railcab.ims.receiving.persistence.mongo.ReceiptDocument;

interface ReceiptMongoSpringRepository extends MongoRepository<ReceiptDocument, String> {
}
