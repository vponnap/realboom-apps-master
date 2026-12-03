package com.railcab.ims.transfer.repository.mongo;

import org.springframework.data.mongodb.repository.MongoRepository;

import com.railcab.ims.transfer.persistence.mongo.TransferOrderDocument;

interface TransferOrderMongoSpringRepository extends MongoRepository<TransferOrderDocument, String> {
}
