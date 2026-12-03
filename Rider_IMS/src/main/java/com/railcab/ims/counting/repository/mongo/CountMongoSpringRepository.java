package com.railcab.ims.counting.repository.mongo;

import org.springframework.data.mongodb.repository.MongoRepository;

import com.railcab.ims.counting.persistence.mongo.CountDocumentMongo;

interface CountMongoSpringRepository extends MongoRepository<CountDocumentMongo, String> {
}
